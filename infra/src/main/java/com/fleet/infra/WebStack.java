package com.fleet.infra;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import software.amazon.awscdk.CfnOutput;
import software.amazon.awscdk.RemovalPolicy;
import software.amazon.awscdk.SecretValue;
import software.amazon.awscdk.Stack;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.services.cloudfront.*;
import software.amazon.awscdk.services.cloudfront.origins.HttpOrigin;
import software.amazon.awscdk.services.cloudfront.origins.S3BucketOrigin;
import software.amazon.awscdk.services.s3.BlockPublicAccess;
import software.amazon.awscdk.services.s3.Bucket;
import software.amazon.awscdk.services.s3.BucketEncryption;
import software.amazon.awscdk.services.s3.deployment.BucketDeployment;
import software.amazon.awscdk.services.s3.deployment.Source;
import software.constructs.Construct;

/**
 * CloudFront in front of everything: the React build from a private S3 bucket, and {@code /api/*}
 * forwarded to API Gateway with the origin secret header. One domain, so no CORS.
 */
public class WebStack extends Stack {

    /** Sends any path that is not a file to index.html, so React Router deep links work. */
    private static final String SPA_REWRITE = """
            function handler(event) {
              var request = event.request;
              if (request.uri.indexOf('.') === -1) {
                request.uri = '/index.html';
              }
              return request;
            }
            """;

    public WebStack(Construct scope, String id, StackProps props, String apiDomain, Path siteDir) {
        super(scope, id, props);

        var bucket = Bucket.Builder.create(this, "SiteBucket")
                .blockPublicAccess(BlockPublicAccess.BLOCK_ALL)
                .encryption(BucketEncryption.S3_MANAGED)
                .enforceSsl(true)
                .removalPolicy(RemovalPolicy.DESTROY)
                .autoDeleteObjects(true)
                .build();

        var spaRewrite = Function.Builder.create(this, "SpaRewrite")
                .runtime(FunctionRuntime.JS_2_0)
                .code(FunctionCode.fromInline(SPA_REWRITE))
                .build();

        // A dynamic reference by name: CloudFormation resolves it at deploy time, so the value is never in
        // the template. (It is visible in the CloudFront origin settings to anyone who can read them.)
        String originSecret = SecretValue.secretsManager(ApiStack.ORIGIN_SECRET_NAME).unsafeUnwrap();
        var apiOrigin = HttpOrigin.Builder.create(apiDomain)
                .protocolPolicy(OriginProtocolPolicy.HTTPS_ONLY)
                .customHeaders(Map.of("X-Origin-Verify", originSecret))
                .build();

        var distribution = Distribution.Builder.create(this, "Distribution")
                .comment("Fleet Management PoC")
                .defaultRootObject("index.html")
                .priceClass(PriceClass.PRICE_CLASS_100)
                .defaultBehavior(BehaviorOptions.builder()
                        .origin(S3BucketOrigin.withOriginAccessControl(bucket))
                        .viewerProtocolPolicy(ViewerProtocolPolicy.REDIRECT_TO_HTTPS)
                        .cachePolicy(CachePolicy.CACHING_OPTIMIZED)
                        .functionAssociations(List.of(FunctionAssociation.builder()
                                .function(spaRewrite)
                                .eventType(FunctionEventType.VIEWER_REQUEST)
                                .build()))
                        .build())
                .additionalBehaviors(Map.of("/api/*", BehaviorOptions.builder()
                        .origin(apiOrigin)
                        .viewerProtocolPolicy(ViewerProtocolPolicy.HTTPS_ONLY)
                        .allowedMethods(AllowedMethods.ALLOW_ALL)
                        .cachePolicy(CachePolicy.CACHING_DISABLED)
                        .originRequestPolicy(OriginRequestPolicy.ALL_VIEWER_EXCEPT_HOST_HEADER)
                        .build()))
                .build();

        BucketDeployment.Builder.create(this, "DeploySite")
                .sources(List.of(Source.asset(siteDir.toString())))
                .destinationBucket(bucket)
                .distribution(distribution)
                .distributionPaths(List.of("/*"))
                .memoryLimit(512)
                .build();

        CfnOutput.Builder.create(this, "AppUrl")
                .description("Open the app here")
                .value("https://" + distribution.getDistributionDomainName())
                .build();
    }
}
