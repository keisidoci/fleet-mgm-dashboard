package com.fleet.vehicle;

import static com.fleet.common.dynamodb.FleetTable.*;

import com.fleet.common.dynamodb.DynamoDbProperties;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.Expression;
import software.amazon.awssdk.enhanced.dynamodb.Key;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.model.QueryConditional;
import software.amazon.awssdk.enhanced.dynamodb.model.TransactPutItemEnhancedRequest;
import software.amazon.awssdk.services.dynamodb.model.TransactionCanceledException;

@Repository
public class VehicleRepository {

    static final String VIN_SK = "VIN";
    private static final Expression ITEM_DOES_NOT_EXIST =
            Expression.builder().expression("attribute_not_exists(" + PK + ")").build();

    private final DynamoDbEnhancedClient enhanced;
    private final DynamoDbTable<VehicleItem> vehicles;
    private final DynamoDbTable<VinLockItem> vinLocks;

    VehicleRepository(DynamoDbEnhancedClient enhanced, DynamoDbProperties props) {
        this.enhanced = enhanced;
        this.vehicles = enhanced.table(props.tableName(), TableSchema.fromBean(VehicleItem.class));
        this.vinLocks = enhanced.table(props.tableName(), TableSchema.fromBean(VinLockItem.class));
    }

    public List<VehicleItem> findAll() {
        return vehicles.index(GSI1)
                .query(QueryConditional.keyEqualTo(k -> k.partitionValue(ALL_VEHICLES)))
                .stream()
                .flatMap(page -> page.items().stream())
                .toList();
    }

    public Optional<VehicleItem> findById(String vehicleId) {
        return Optional.ofNullable(vehicles.getItem(Key.builder().partitionValue(vehiclePk(vehicleId)).sortValue(META).build()));
    }

    /**
     * Writes the vehicle and its VIN lock in one transaction, so two vehicles can never share a VIN,
     * even when two requests race.
     *
     * @throws DuplicateVinException if the VIN is already taken
     */
    public void create(VehicleItem vehicle) {
        try {
            enhanced.transactWriteItems(r -> r
                    .addPutItem(vehicles, TransactPutItemEnhancedRequest.builder(VehicleItem.class)
                            .item(vehicle).conditionExpression(ITEM_DOES_NOT_EXIST).build())
                    .addPutItem(vinLocks, TransactPutItemEnhancedRequest.builder(VinLockItem.class)
                            .item(vinLock(vehicle)).conditionExpression(ITEM_DOES_NOT_EXIST).build()));
        } catch (TransactionCanceledException e) {
            var reasons = e.cancellationReasons();
            if (reasons.size() > 1 && "ConditionalCheckFailed".equals(reasons.get(1).code())) {
                throw new DuplicateVinException(vehicle.getVin());
            }
            throw e;
        }
    }

    /** Builds the keys for a new vehicle item. */
    public static void assignKeys(VehicleItem vehicle) {
        vehicle.setPk(vehiclePk(vehicle.getVehicleId()));
        vehicle.setSk(META);
        vehicle.setGsi1Pk(ALL_VEHICLES);
        vehicle.setGsi1Sk(vehicle.getVehicleId());
        vehicle.setEntityType("Vehicle");
    }

    public static VinLockItem vinLock(VehicleItem vehicle) {
        var lock = new VinLockItem();
        lock.setPk(vinPk(vehicle.getVin()));
        lock.setSk(VIN_SK);
        lock.setEntityType("VinLock");
        lock.setVehicleId(vehicle.getVehicleId());
        return lock;
    }
}
