package com.fleet.infra;

import software.amazon.awscdk.RemovalPolicy;
import software.amazon.awscdk.Stack;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.services.dynamodb.*;
import software.constructs.Construct;

/** The single DynamoDB table (key layout in docs/ARCHITECTURE.md §3). */
public class DataStack extends Stack {

    public static final String TABLE_NAME = "fleet";

    private final Table table;

    public DataStack(Construct scope, String id, StackProps props) {
        super(scope, id, props);
        table = Table.Builder.create(this, "FleetTable")
                .tableName(TABLE_NAME)
                .partitionKey(stringKey("PK"))
                .sortKey(stringKey("SK"))
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .pointInTimeRecoverySpecification(PointInTimeRecoverySpecification.builder()
                        .pointInTimeRecoveryEnabled(true)
                        .build())
                .stream(StreamViewType.NEW_AND_OLD_IMAGES)
                // PoC: `cdk destroy` removes the data too.
                .removalPolicy(RemovalPolicy.DESTROY)
                .build();
        table.addGlobalSecondaryIndex(index("GSI1"));
        table.addGlobalSecondaryIndex(index("GSI2"));
    }

    public ITable getTable() {
        return table;
    }

    private static Attribute stringKey(String name) {
        return Attribute.builder().name(name).type(AttributeType.STRING).build();
    }

    private static GlobalSecondaryIndexProps index(String name) {
        return GlobalSecondaryIndexProps.builder()
                .indexName(name)
                .partitionKey(stringKey(name + "PK"))
                .sortKey(stringKey(name + "SK"))
                .projectionType(ProjectionType.ALL)
                .build();
    }
}
