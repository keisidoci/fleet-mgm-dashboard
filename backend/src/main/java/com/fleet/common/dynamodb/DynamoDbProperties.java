package com.fleet.common.dynamodb;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * DynamoDB settings. {@code region} and {@code endpoint} are only set for DynamoDB Local;
 * on AWS the SDK resolves the region and credentials from the ECS task environment.
 */
@ConfigurationProperties("fleet.dynamodb")
public record DynamoDbProperties(String tableName, String region, URI endpoint, boolean createTable) {}
