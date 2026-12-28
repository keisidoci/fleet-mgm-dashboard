package com.fleet.vehicle;

import com.fleet.common.dynamodb.Counters;
import com.fleet.common.web.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;

@Service
public class VehicleService {

    public static final String COUNTER_NAME = "VEHICLE";

    private final VehicleRepository repository;
    private final Counters counters;
    private final Clock clock;

    VehicleService(VehicleRepository repository, Counters counters, Clock clock) {
        this.repository = repository;
        this.counters = counters;
        this.clock = clock;
    }

    public List<VehicleResponse> findAll() {
        return repository.findAll().stream()
                .map(VehicleResponse::from)
                .sorted(Comparator.comparing(VehicleResponse::vehicleId))
                .toList();
    }

    public VehicleResponse findById(String vehicleId) {
        return repository.findById(vehicleId)
                .map(VehicleResponse::from)
                .orElseThrow(() -> new NotFoundException("Vehicle " + vehicleId + " was not found"));
    }

    public VehicleResponse create(CreateVehicleRequest request) {
        var item = new VehicleItem();
        item.setVehicleId(vehicleId(counters.next(COUNTER_NAME)));
        item.setMake(request.make().trim());
        item.setModel(request.model().trim());
        item.setYear(request.year());
        item.setVin(request.vin().toUpperCase(Locale.ROOT));
        item.setStatus(request.status());
        item.setCurrentMileage(request.currentMileage());
        item.setLastServiceDate(request.lastServiceDate());
        item.setLicensePlate(request.licensePlate().trim());
        item.setColor(request.color());
        item.setPurchaseDate(request.purchaseDate());
        item.setFuelType(request.fuelType());
        item.setTransmission(request.transmission());
        item.setPurchasePrice(request.purchasePrice());
        item.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes());
        item.setCreatedAt(Instant.now(clock));
        VehicleRepository.assignKeys(item);
        repository.create(item);
        return VehicleResponse.from(item);
    }

    /** VEH-001 style ids, matching the seed data. */
    public static String vehicleId(long number) {
        return "VEH-%03d".formatted(number);
    }
}
