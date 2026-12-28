package com.fleet.vehicle;

import com.fleet.common.validation.NotFutureYear;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Body of POST /api/v1/vehicles. Rules mirror the frontend form (task spec §2.3). */
public record CreateVehicleRequest(
        @NotBlank @Size(max = 50) String make,
        @NotBlank @Size(max = 50) String model,
        @NotNull @Min(1990) @NotFutureYear Integer year,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9]{17}$", message = "must be exactly 17 letters or digits") String vin,
        @NotBlank @Size(max = 15) String licensePlate,
        @NotBlank @Size(max = 30) String color,
        @NotNull @Pattern(regexp = "Active|Maintenance|Retired", message = "must be Active, Maintenance or Retired") String status,
        @NotNull @PastOrPresent LocalDate purchaseDate,
        @NotNull @PositiveOrZero Integer currentMileage,
        @PastOrPresent LocalDate lastServiceDate,
        @Pattern(regexp = "Gasoline|Diesel|Electric|Hybrid", message = "must be Gasoline, Diesel, Electric or Hybrid") String fuelType,
        @Pattern(regexp = "Automatic|Manual", message = "must be Automatic or Manual") String transmission,
        @PositiveOrZero BigDecimal purchasePrice,
        @Size(max = 2000) String notes) {}
