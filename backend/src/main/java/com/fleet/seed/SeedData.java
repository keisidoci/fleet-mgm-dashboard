package com.fleet.seed;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Shapes of the JSON files in {@code resources/seed}. */
final class SeedData {

    private SeedData() {}

    record Vehicle(String vehicleId, String make, String model, int year, String vin, String status,
                   int currentMileage, LocalDate lastServiceDate) {}

    record Driver(String driverId, String firstName, String lastName, String licenseNumber, String phone,
                  String email, String status) {}

    record Assignment(String assignmentId, String vehicleId, String driverId, String driverName,
                      LocalDate startDate, LocalDate endDate) {}

    record Maintenance(String recordId, String vehicleId, LocalDate date, String serviceType, BigDecimal cost,
                       int mileage, String technicianNotes) {}

    record Fuel(String recordId, String vehicleId, LocalDate date, BigDecimal gallons, BigDecimal cost,
                int mileage, String location) {}
}
