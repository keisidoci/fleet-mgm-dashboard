package com.fleet.vehicle;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Vehicle as the frontend sees it (same shape as the frontend {@code Vehicle} type). */
public record VehicleResponse(
        String vehicleId,
        String make,
        String model,
        Integer year,
        String vin,
        String status,
        Integer currentMileage,
        LocalDate lastServiceDate,
        String assignedDriver,
        String licensePlate,
        String color,
        LocalDate purchaseDate,
        String fuelType,
        String transmission,
        BigDecimal purchasePrice,
        String notes) {

    static final String UNASSIGNED = "Unassigned";

    static VehicleResponse from(VehicleItem v) {
        return new VehicleResponse(v.getVehicleId(), v.getMake(), v.getModel(), v.getYear(), v.getVin(),
                v.getStatus(), v.getCurrentMileage(), v.getLastServiceDate(),
                v.getCurrentDriverName() != null ? v.getCurrentDriverName() : UNASSIGNED,
                v.getLicensePlate(), v.getColor(), v.getPurchaseDate(), v.getFuelType(), v.getTransmission(),
                v.getPurchasePrice(), v.getNotes());
    }
}
