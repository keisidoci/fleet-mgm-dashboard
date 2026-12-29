package com.fleet.infra;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import software.amazon.awscdk.Duration;
import software.amazon.awscdk.RemovalPolicy;
import software.amazon.awscdk.Stack;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.aws_apigatewayv2_integrations.HttpServiceDiscoveryIntegration;
import software.amazon.awscdk.aws_apigatewayv2_integrations.HttpServiceDiscoveryIntegrationProps;
import software.amazon.awscdk.services.apigatewayv2.*;
import software.amazon.awscdk.services.applicationautoscaling.EnableScalingProps;
import software.amazon.awscdk.services.dynamodb.ITable;
import software.amazon.awscdk.services.ec2.*;
import software.amazon.awscdk.services.ecr.assets.Platform;
import software.amazon.awscdk.services.ecs.*;
import software.amazon.awscdk.services.logs.LogGroup;
import software.amazon.awscdk.services.logs.RetentionDays;
import software.amazon.awscdk.services.secretsmanager.ISecret;
import software.amazon.awscdk.services.secretsmanager.SecretStringGenerator;
import software.amazon.awscdk.services.servicediscovery.DnsRecordType;
import software.amazon.awscdk.services.servicediscovery.PrivateDnsNamespace;
import software.constructs.Construct;

/**
 * The Spring Boot API on ECS Fargate (Spot by default), reachable only through
 * API Gateway HTTP API → VPC Link → Cloud Map. No load balancer.
 */
public class ApiStack extends Stack {

    /** Name of the secret CloudFront sends as {@code X-Origin-Verify}; the Web stack reads it by name. */
    public static final String ORIGIN_SECRET_NAME = "fleet/origin-verify";

    private static final int PORT = 8080;
    private static final String HEALTH_CHECK =
            "bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf \"GET /actuator/health/readiness HTTP/1.0\\r\\n\\r\\n\" >&3 && grep -q UP <&3'";

    /**
     * @param backendDir directory with the Dockerfile and {@code build/libs/app.jar}
     * @param onDemand   run on regular Fargate instead of Fargate Spot (e.g. on presentation day)
     */
    public record Config(IVpc vpc, ITable table, Path backendDir, boolean onDemand) {}

    private final String apiDomain;

    public ApiStack(Construct scope, String id, StackProps props, Config config) {
        super(scope, id, props);
        IVpc vpc = config.vpc();
        SubnetSelection publicSubnets = SubnetSelection.builder().subnetType(SubnetType.PUBLIC).build();

        ISecret originSecret = software.amazon.awscdk.services.secretsmanager.Secret.Builder.create(this, "OriginSecret")
                .secretName(ORIGIN_SECRET_NAME)
                .description("Shared secret CloudFront adds to API requests (X-Origin-Verify header)")
                .generateSecretString(SecretStringGenerator.builder().excludePunctuation(true).passwordLength(40).build())
                .removalPolicy(RemovalPolicy.DESTROY)
                .build();

        var cluster = Cluster.Builder.create(this, "Cluster")
                .vpc(vpc)
                .enableFargateCapacityProviders(true)
                .build();
        var namespace = PrivateDnsNamespace.Builder.create(this, "Namespace")
                .name("fleet.internal")
                .vpc(vpc)
                .build();
        var logGroup = LogGroup.Builder.create(this, "ApiLogs")
                .retention(RetentionDays.ONE_WEEK)
                .removalPolicy(RemovalPolicy.DESTROY)
                .build();

        var task = FargateTaskDefinition.Builder.create(this, "ApiTask")
                .cpu(256)
                .memoryLimitMiB(1024)
                .runtimePlatform(RuntimePlatform.builder()
                        .cpuArchitecture(CpuArchitecture.X86_64)
                        .operatingSystemFamily(OperatingSystemFamily.LINUX)
                        .build())
                .build();
        task.addContainer("api", ContainerDefinitionOptions.builder()
                .image(ContainerImage.fromAsset(config.backendDir().toString(),
                        AssetImageProps.builder().platform(Platform.LINUX_AMD64).build()))
                .portMappings(List.of(PortMapping.builder().containerPort(PORT).name("http").build()))
                .environment(Map.of(
                        "SPRING_PROFILES_ACTIVE", "aws",
                        "AWS_REGION", getRegion(),
                        "FLEET_DYNAMODB_TABLE_NAME", config.table().getTableName(),
                        "FLEET_SEED_ENABLED", "true"))
                .secrets(Map.of("FLEET_SECURITY_ORIGIN_SECRET", Secret.fromSecretsManager(originSecret)))
                .logging(LogDriver.awsLogs(AwsLogDriverProps.builder().logGroup(logGroup).streamPrefix("api").build()))
                .healthCheck(HealthCheck.builder()
                        .command(List.of("CMD-SHELL", HEALTH_CHECK))
                        .interval(Duration.seconds(30))
                        .timeout(Duration.seconds(5))
                        .retries(3)
                        // 0.25 vCPU: Spring Boot needs a while to start.
                        .startPeriod(Duration.seconds(120))
                        .build())
                .build());
        config.table().grantReadWriteData(task.getTaskRole());

        var vpcLinkSg = SecurityGroup.Builder.create(this, "VpcLinkSg")
                .vpc(vpc)
                .description("API Gateway VPC Link")
                .build();
        var serviceSg = SecurityGroup.Builder.create(this, "ServiceSg")
                .vpc(vpc)
                .description("API tasks: inbound only from the API Gateway VPC Link")
                .build();
        serviceSg.addIngressRule(vpcLinkSg, Port.tcp(PORT), "API Gateway VPC Link");

        var service = FargateService.Builder.create(this, "ApiService")
                .cluster(cluster)
                .taskDefinition(task)
                .desiredCount(1)
                .minHealthyPercent(100)
                .maxHealthyPercent(200)
                // Public IP for outbound calls (ECR, Secrets Manager, CloudWatch) instead of a NAT gateway.
                .assignPublicIp(true)
                .vpcSubnets(publicSubnets)
                .securityGroups(List.of(serviceSg))
                .capacityProviderStrategies(List.of(CapacityProviderStrategy.builder()
                        .capacityProvider(config.onDemand() ? "FARGATE" : "FARGATE_SPOT")
                        .weight(1)
                        .build()))
                .circuitBreaker(DeploymentCircuitBreaker.builder().enable(true).rollback(true).build())
                .cloudMapOptions(CloudMapOptions.builder()
                        .cloudMapNamespace(namespace)
                        .name("api")
                        .dnsRecordType(DnsRecordType.SRV)
                        .containerPort(PORT)
                        .build())
                .build();
        service.autoScaleTaskCount(EnableScalingProps.builder().minCapacity(1).maxCapacity(2).build())
                .scaleOnCpuUtilization("Cpu", CpuUtilizationScalingProps.builder().targetUtilizationPercent(70).build());

        var vpcLink = VpcLink.Builder.create(this, "VpcLink")
                .vpc(vpc)
                .subnets(publicSubnets)
                .securityGroups(List.of(vpcLinkSg))
                .build();
        var api = HttpApi.Builder.create(this, "HttpApi")
                .apiName("fleet-api")
                .createDefaultStage(false)
                .build();
        api.addRoutes(AddRoutesOptions.builder()
                .path("/api/{proxy+}")
                .methods(List.of(HttpMethod.ANY))
                .integration(new HttpServiceDiscoveryIntegration("ApiIntegration", service.getCloudMapService(),
                        HttpServiceDiscoveryIntegrationProps.builder().vpcLink(vpcLink).build()))
                .build());
        HttpStage.Builder.create(this, "DefaultStage")
                .httpApi(api)
                .stageName("$default")
                .autoDeploy(true)
                .throttle(ThrottleSettings.builder().rateLimit(20).burstLimit(50).build())
                .build();

        apiDomain = api.getApiId() + ".execute-api." + getRegion() + "." + getUrlSuffix();
    }

    /** Host name of the HTTP API, used as the CloudFront origin. */
    public String getApiDomain() {
        return apiDomain;
    }
}
