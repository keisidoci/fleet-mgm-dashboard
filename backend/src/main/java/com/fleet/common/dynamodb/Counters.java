package com.fleet.common.dynamodb;

import java.util.Map;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;

/** Atomic counters (one item per name) used for readable sequential ids such as VEH-301. */
@Component
public class Counters {

    private final DynamoDbClient client;
    private final String table;

    Counters(DynamoDbClient client, DynamoDbProperties props) {
        this.client = client;
        this.table = props.tableName();
    }

    /** Increments the counter and returns the new value. */
    public long next(String name) {
        var result = client.updateItem(r -> r.tableName(table)
                .key(key(name))
                .updateExpression("ADD #v :one")
                .expressionAttributeNames(Map.of("#v", "value"))
                .expressionAttributeValues(Map.of(":one", AttributeValue.fromN("1")))
                .returnValues(ReturnValue.UPDATED_NEW));
        return Long.parseLong(result.attributes().get("value").n());
    }

    /** Raises the counter to at least {@code value}, e.g. after seeding ids up to that number. */
    public void ensureAtLeast(String name, long value) {
        var current = client.getItem(r -> r.tableName(table).key(key(name)).consistentRead(true)).item();
        long now = current.containsKey("value") ? Long.parseLong(current.get("value").n()) : 0;
        if (now < value) {
            client.putItem(r -> r.tableName(table).item(Map.of(
                    FleetTable.PK, AttributeValue.fromS("COUNTER"),
                    FleetTable.SK, AttributeValue.fromS(name),
                    "value", AttributeValue.fromN(Long.toString(value)))));
        }
    }

    private static Map<String, AttributeValue> key(String name) {
        return Map.of(FleetTable.PK, AttributeValue.fromS("COUNTER"), FleetTable.SK, AttributeValue.fromS(name));
    }
}
