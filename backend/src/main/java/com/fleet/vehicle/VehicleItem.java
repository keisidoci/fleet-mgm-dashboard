package com.fleet.vehicle;

import com.fleet.common.dynamodb.FleetTable;
import com.fleet.common.dynamodb.TableItem;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;

/** Vehicle: PK=VEHICLE#id, SK=META, GSI1=VEHICLES/id. */
@DynamoDbBean
public class VehicleItem extends TableItem {

    private String gsi1Pk;
    private String gsi1Sk;
    private String vehicleId;
    private String make;
    private String model;
    private Integer year;
    private String vin;
    private String status;
    private Integer currentMileage;
    private LocalDate lastServiceDate;
    private String licensePlate;
    private String color;
    private LocalDate purchaseDate;
    private String fuelType;
    private String transmission;
    private BigDecimal purchasePrice;
    private String notes;
    private String currentDriverId;
    private String currentDriverName;
    private Instant createdAt;

    @DynamoDbSecondaryPartitionKey(indexNames = FleetTable.GSI1)
    @DynamoDbAttribute(FleetTable.GSI1_PK)
    public String getGsi1Pk() {
        return gsi1Pk;
    }

    public void setGsi1Pk(String gsi1Pk) {
        this.gsi1Pk = gsi1Pk;
    }

    @DynamoDbSecondarySortKey(indexNames = FleetTable.GSI1)
    @DynamoDbAttribute(FleetTable.GSI1_SK)
    public String getGsi1Sk() {
        return gsi1Sk;
    }

    public void setGsi1Sk(String gsi1Sk) {
        this.gsi1Sk = gsi1Sk;
    }

    public String getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(String vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getMake() {
        return make;
    }

    public void setMake(String make) {
        this.make = make;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Integer getYear() {
        return year;
    }

    public void setYear(Integer year) {
        this.year = year;
    }

    public String getVin() {
        return vin;
    }

    public void setVin(String vin) {
        this.vin = vin;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getCurrentMileage() {
        return currentMileage;
    }

    public void setCurrentMileage(Integer currentMileage) {
        this.currentMileage = currentMileage;
    }

    public LocalDate getLastServiceDate() {
        return lastServiceDate;
    }

    public void setLastServiceDate(LocalDate lastServiceDate) {
        this.lastServiceDate = lastServiceDate;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public LocalDate getPurchaseDate() {
        return purchaseDate;
    }

    public void setPurchaseDate(LocalDate purchaseDate) {
        this.purchaseDate = purchaseDate;
    }

    public String getFuelType() {
        return fuelType;
    }

    public void setFuelType(String fuelType) {
        this.fuelType = fuelType;
    }

    public String getTransmission() {
        return transmission;
    }

    public void setTransmission(String transmission) {
        this.transmission = transmission;
    }

    public BigDecimal getPurchasePrice() {
        return purchasePrice;
    }

    public void setPurchasePrice(BigDecimal purchasePrice) {
        this.purchasePrice = purchasePrice;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getCurrentDriverId() {
        return currentDriverId;
    }

    public void setCurrentDriverId(String currentDriverId) {
        this.currentDriverId = currentDriverId;
    }

    public String getCurrentDriverName() {
        return currentDriverName;
    }

    public void setCurrentDriverName(String currentDriverName) {
        this.currentDriverName = currentDriverName;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
