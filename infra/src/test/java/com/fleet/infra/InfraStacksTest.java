package com.fleet.infra;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import software.amazon.awscdk.App;
import software.amazon.awscdk.Environment;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.assertions.Match;
import software.amazon.awscdk.assertions.Template;

/** Guards the cost and security decisions in the synthesized templates. */
class InfraStacksTest {

    @TempDir
    static Path tmp;

    static Template network;
    static Template data;
    static Template api;
    static Template web;
    static Template cicd;

    @BeforeAll
    static void synth() throws IOException {
        Path backend = Files.createDirectories(tmp.resolve("backend"));
        Files.writeString(backend.resolve("Dockerfile"), "FROM scratch\n");
        Path site = Files.createDirectories(tmp.resolve("site"));
        Files.writeString(site.resolve("index.html"), "<html></html>");

        var app = new App();
        var props = StackProps.builder()
                .env(Environment.builder().account("123456789012").region(FleetInfraApp.REGION).build())
                .build();
        var networkStack = new NetworkStack(app, "Network", props);
        var dataStack = new DataStack(app, "Data", props);
        var apiStack = new ApiStack(app, "Api", props,
                new ApiStack.Config(networkStack.getVpc(), dataStack.getTable(), backend, false));
        var webStack = new WebStack(app, "Web", props, apiStack.getApiDomain(), site);
        var cicdStack = new CiCdStack(app, "CiCd", props, "owner/repo");

        network = Template.fromStack(networkStack);
        data = Template.fromStack(dataStack);
        api = Template.fromStack(apiStack);
        web = Template.fromStack(webStack);
        cicd = Template.fromStack(cicdStack);
    }

    @Test
    void networkHasNoNatGatewayAndFreeGatewayEndpoints() {
        network.resourceCountIs("AWS::EC2::NatGateway", 0);
        network.resourceCountIs("AWS::EC2::VPCEndpoint", 2);
    }

    @Test
    void tableUsesOnDemandBillingAndTwoIndexes() {
        data.hasResourceProperties("AWS::DynamoDB::Table", Map.of(
                "TableName", "fleet",
                "BillingMode", "PAY_PER_REQUEST",
                "GlobalSecondaryIndexes", Match.arrayWith(List.of(
                        Match.objectLike(Map.of("IndexName", "GSI1")),
                        Match.objectLike(Map.of("IndexName", "GSI2"))))));
    }

    @Test
    void serviceRunsSmallTaskOnFargateSpot() {
        api.hasResourceProperties("AWS::ECS::TaskDefinition", Map.of("Cpu", "256", "Memory", "1024"));
        api.hasResourceProperties("AWS::ECS::Service", Map.of(
                "CapacityProviderStrategy", List.of(Map.of("CapacityProvider", "FARGATE_SPOT", "Weight", 1))));
        api.resourceCountIs("AWS::ElasticLoadBalancingV2::LoadBalancer", 0);
    }

    @Test
    void apiGatewayProxiesOnlyApiPathsThroughVpcLink() {
        api.hasResourceProperties("AWS::ApiGatewayV2::Route", Map.of("RouteKey", "ANY /api/{proxy+}"));
        api.hasResourceProperties("AWS::ApiGatewayV2::Integration", Map.of("ConnectionType", "VPC_LINK"));
        api.resourceCountIs("AWS::ApiGatewayV2::VpcLink", 1);
    }

    @Test
    void cloudFrontSendsOriginSecretToApiWithoutPuttingItInTheTemplate() {
        web.hasResourceProperties("AWS::CloudFront::Distribution", Map.of(
                "DistributionConfig", Match.objectLike(Map.of(
                        "CacheBehaviors", List.of(Match.objectLike(Map.of("PathPattern", "/api/*")))))));
        String json = web.toJSON().toString();
        assertThat(json).contains("{{resolve:secretsmanager:" + ApiStack.ORIGIN_SECRET_NAME);
    }

    @Test
    void deployRoleIsLimitedToMainBranch() {
        cicd.hasResourceProperties("AWS::IAM::Role", Map.of(
                "RoleName", "fleet-github-deploy",
                "AssumeRolePolicyDocument", Match.objectLike(Map.of(
                        "Statement", List.of(Match.objectLike(Map.of(
                                "Condition", Map.of("StringEquals", Map.of(
                                        "token.actions.githubusercontent.com:aud", "sts.amazonaws.com",
                                        "token.actions.githubusercontent.com:sub", "repo:owner/repo:ref:refs/heads/main")))))))));
    }
}
