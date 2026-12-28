package com.fleet.common.dynamodb;

/**
 * Key layout of the single {@code fleet} table. See docs/ARCHITECTURE.md §3.
 */
public final class FleetTable {

    public static final String PK = "PK";
    public static final String SK = "SK";
    public static final String GSI1 = "GSI1";
    public static final String GSI1_PK = "GSI1PK";
    public static final String GSI1_SK = "GSI1SK";
    public static final String GSI2 = "GSI2";
    public static final String GSI2_PK = "GSI2PK";
    public static final String GSI2_SK = "GSI2SK";

    public static final String META = "META";
    public static final String ALL_VEHICLES = "VEHICLES";
    public static final String ALL_DRIVERS = "DRIVERS";
    public static final String ALL_MAINTENANCE = "MAINT";

    private FleetTable() {}

    public static String vehiclePk(String vehicleId) {
        return "VEHICLE#" + vehicleId;
    }

    public static String driverPk(String driverId) {
        return "DRIVER#" + driverId;
    }

    public static String vinPk(String vin) {
        return "VIN#" + vin;
    }
}
