package com.fleet.maintenance;

import com.fleet.common.dynamodb.FleetTable;
import com.fleet.common.dynamodb.TableItem;
import java.math.BigDecimal;
import java.time.LocalDate;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;

/** Completed maintenance: PK=VEHICLE#vid, SK=MAINT#date#id, GSI2=MAINT/date#id. */
@DynamoDbBean
public class MaintenanceRecordItem extends TableItem {

    private String gsi2Pk;
    private String gsi2Sk;
    private String recordId;
    private String vehicleId;
    private LocalDate date;
    private String serviceType;
    private BigDecimal cost;
    private Integer mileage;
    private String technicianNotes;

    @DynamoDbSecondaryPartitionKey(indexNames = FleetTable.GSI2)
    @DynamoDbAttribute(FleetTable.GSI2_PK)
    public String getGsi2Pk() {
        return gsi2Pk;
    }

    public void setGsi2Pk(String gsi2Pk) {
        this.gsi2Pk = gsi2Pk;
    }

    @DynamoDbSecondarySortKey(indexNames = FleetTable.GSI2)
    @DynamoDbAttribute(FleetTable.GSI2_SK)
    public String getGsi2Sk() {
        return gsi2Sk;
    }

    public void setGsi2Sk(String gsi2Sk) {
        this.gsi2Sk = gsi2Sk;
    }

    public String getRecordId() {
        return recordId;
    }

    public void setRecordId(String recordId) {
        this.recordId = recordId;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public String getServiceType() {
        return serviceType;
    }

    public void setServiceType(String serviceType) {
        this.serviceType = serviceType;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public void setCost(BigDecimal cost) {
        this.cost = cost;
    }

    public Integer getMileage() {
        return mileage;
    }

    public void setMileage(Integer mileage) {
        this.mileage = mileage;
    }

    public String getTechnicianNotes() {
        return technicianNotes;
    }

    public void setTechnicianNotes(String technicianNotes) {
        this.technicianNotes = technicianNotes;
    }
}
