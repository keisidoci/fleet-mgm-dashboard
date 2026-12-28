package com.fleet.vehicle;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/vehicles")
class VehicleController {

    private final VehicleService service;

    VehicleController(VehicleService service) {
        this.service = service;
    }

    @GetMapping
    List<VehicleResponse> list() {
        return service.findAll();
    }

    @GetMapping("/{vehicleId}")
    VehicleResponse get(@PathVariable String vehicleId) {
        return service.findById(vehicleId);
    }

    @PostMapping
    ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest request) {
        var created = service.create(request);
        return ResponseEntity.created(URI.create("/api/v1/vehicles/" + created.vehicleId())).body(created);
    }
}
