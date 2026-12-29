package com.fleet.infra;

import java.util.List;
import java.util.Map;
import software.amazon.awscdk.CfnOutput;
import software.amazon.awscdk.Duration;
import software.amazon.awscdk.Stack;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.services.iam.OidcProviderNative;
import software.amazon.awscdk.services.iam.PolicyStatement;
import software.amazon.awscdk.services.iam.Role;
import software.amazon.awscdk.services.iam.WebIdentityPrincipal;
import software.constructs.Construct;

/**
 * Lets GitHub Actions deploy without stored AWS keys: GitHub's OIDC provider plus a role that only
 * this repository's {@code main} branch can assume. The role may only assume the CDK bootstrap roles,
 * which do the actual deployment.
 */
public class CiCdStack extends Stack {

    private static final String GITHUB_OIDC = "token.actions.githubusercontent.com";

    public CiCdStack(Construct scope, String id, StackProps props, String repository) {
        super(scope, id, props);

        var provider = OidcProviderNative.Builder.create(this, "GitHubOidc")
                .url("https://" + GITHUB_OIDC)
                .clientIds(List.of("sts.amazonaws.com"))
                .build();

        var role = Role.Builder.create(this, "GitHubDeployRole")
                .roleName("fleet-github-deploy")
                .description("GitHub Actions deploys of " + repository + " (main branch only)")
                .maxSessionDuration(Duration.hours(1))
                .assumedBy(new WebIdentityPrincipal(provider.getOidcProviderArn(), Map.of(
                        "StringEquals", Map.of(
                                GITHUB_OIDC + ":aud", "sts.amazonaws.com",
                                GITHUB_OIDC + ":sub", "repo:" + repository + ":ref:refs/heads/main"))))
                .build();
        role.addToPrincipalPolicy(PolicyStatement.Builder.create()
                .actions(List.of("sts:AssumeRole"))
                .resources(List.of("arn:" + getPartition() + ":iam::" + getAccount() + ":role/cdk-hnb659fds-*-role-"
                        + getAccount() + "-" + getRegion()))
                .build());

        CfnOutput.Builder.create(this, "DeployRoleArn")
                .description("Set as the GitHub repository variable AWS_DEPLOY_ROLE_ARN")
                .value(role.getRoleArn())
                .build();
    }
}
