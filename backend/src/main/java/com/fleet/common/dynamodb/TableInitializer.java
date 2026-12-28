package com.fleet.common.dynamodb;

import static com.fleet.common.dynamodb.FleetTable.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.*;

/**
 * Creates the table for DynamoDB Local and tests. On AWS the table belongs to the CDK stack,
 * so this runs only when {@code fleet.dynamodb.create-table=true}.
 */
@Component
@Order(1)
@ConditionalOnProperty(name = "fleet.dynamodb.create-table", havingValue = "true")
class TableInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(TableInitializer.class);

    private final DynamoDbClient client;
    private final DynamoDbProperties props;

    TableInitializer(DynamoDbClient client, DynamoDbProperties props) {
        this.client = client;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        String table = props.tableName();
        if (client.listTables().tableNames().contains(table)) {
            return;
        }
        client.createTable(r -> r.tableName(table)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .attributeDefinitions(
                        stringAttr(PK), stringAttr(SK),
                        stringAttr(GSI1_PK), stringAttr(GSI1_SK),
                        stringAttr(GSI2_PK), stringAttr(GSI2_SK))
                .keySchema(hash(PK), range(SK))
                .globalSecondaryIndexes(index(GSI1, GSI1_PK, GSI1_SK), index(GSI2, GSI2_PK, GSI2_SK)));
        client.waiter().waitUntilTableExists(r -> r.tableName(table));
        log.info("Created DynamoDB table {}", table);
    }

    private static AttributeDefinition stringAttr(String name) {
        return AttributeDefinition.builder().attributeName(name).attributeType(ScalarAttributeType.S).build();
    }

    private static KeySchemaElement hash(String name) {
        return KeySchemaElement.builder().attributeName(name).keyType(KeyType.HASH).build();
    }

    private static KeySchemaElement range(String name) {
        return KeySchemaElement.builder().attributeName(name).keyType(KeyType.RANGE).build();
    }

    private static GlobalSecondaryIndex index(String name, String pk, String sk) {
        return GlobalSecondaryIndex.builder()
                .indexName(name)
                .keySchema(hash(pk), range(sk))
                .projection(p -> p.projectionType(ProjectionType.ALL))
                .build();
    }
}
