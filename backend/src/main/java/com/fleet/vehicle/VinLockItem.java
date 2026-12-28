package com.fleet.vehicle;

import com.fleet.common.dynamodb.TableItem;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;

/** Uniqueness lock for a VIN: PK=VIN#vin, SK=VIN. Written in the same transaction as the vehicle. */
@DynamoDbBean
public class VinLockItem extends TableItem {

    private String vehicleId;

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }
}
