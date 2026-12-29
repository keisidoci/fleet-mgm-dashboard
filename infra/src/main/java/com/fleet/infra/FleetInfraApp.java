package com.fleet.infra;

import java.nio.file.Path;
import software.amazon.awscdk.App;
import software.amazon.awscdk.Environment;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.Tags;

/**
 * The CDK app: one environment in eu-central-1. Stacks are deployed together with
 * {@code cdk deploy --all}. See docs/ARCHITECTURE.md §7.
 */
public final class FleetInfraApp {

    public static final String REGION = "eu-central-1";

    private FleetInfraApp() {}

    public static void main(String[] args) {
        var app = new App();
        var props = StackProps.builder()
                .env(Environment.builder().account(System.getenv("CDK_DEFAULT_ACCOUNT")).region(REGION).build())
                .build();
        String capacity = (String) app.getNode().tryGetContext("capacity");
        String repository = (String) app.getNode().tryGetContext("githubRepository");

        var network = new NetworkStack(app, "Fleet-Network", props);
        var data = new DataStack(app, "Fleet-Data", props);
        var api = new ApiStack(app, "Fleet-Api", props, new ApiStack.Config(
                network.getVpc(), data.getTable(), Path.of("backend"), "FARGATE".equals(capacity)));
        var web = new WebStack(app, "Fleet-Web", props, api.getApiDomain(), Path.of("frontend", "dist"));
        web.addStackDependency(api);
        new CiCdStack(app, "Fleet-CiCd", props, repository);

        Tags.of(app).add("project", "fleet-mgm-dashboard");
        app.synth();
    }
}
