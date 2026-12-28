package com.fleet.vehicle;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Year;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Runs the real API against DynamoDB Local in a container, with the demo fleet seeded. */
@SpringBootTest
@Testcontainers
class VehicleApiIntegrationTest {

    @Container
    static final GenericContainer<?> DYNAMODB = new GenericContainer<>("amazon/dynamodb-local:latest")
            .withCommand("-jar", "DynamoDBLocal.jar", "-sharedDb", "-inMemory")
            .withExposedPorts(8000);

    @DynamicPropertySource
    static void dynamoProperties(DynamicPropertyRegistry registry) {
        registry.add("fleet.dynamodb.endpoint", () -> "http://" + DYNAMODB.getHost() + ":" + DYNAMODB.getMappedPort(8000));
        registry.add("fleet.dynamodb.region", () -> "eu-central-1");
        registry.add("fleet.dynamodb.create-table", () -> "true");
        registry.add("fleet.seed.enabled", () -> "true");
    }

    @Autowired
    WebApplicationContext context;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void listsTheSeededFleetWithCurrentDrivers() throws Exception {
        mvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(300)))
                .andExpect(jsonPath("$[0].vehicleId").value("VEH-001"))
                .andExpect(jsonPath("$[0].assignedDriver").value("John Smith"))
                .andExpect(jsonPath("$[0].licensePlate").doesNotExist());
    }

    @Test
    void returnsOneVehicle() throws Exception {
        mvc.perform(get("/api/v1/vehicles/VEH-004"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.make").value("Kia"))
                .andExpect(jsonPath("$.assignedDriver").value("Driver User"));
    }

    @Test
    void unknownVehicleIsA404Problem() throws Exception {
        mvc.perform(get("/api/v1/vehicles/VEH-999"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Vehicle VEH-999 was not found"));
    }

    @Test
    void createsAVehicleWithTheNextSequentialId() throws Exception {
        mvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON).content(body("1FTBR1C82PKA00001")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/v1/vehicles/VEH-3")))
                .andExpect(jsonPath("$.vehicleId", matchesPattern("VEH-3\\d\\d")))
                .andExpect(jsonPath("$.vin").value("1FTBR1C82PKA00001"))
                .andExpect(jsonPath("$.assignedDriver").value("Unassigned"));
    }

    @Test
    void rejectsADuplicateVinWithA409() throws Exception {
        String vin = "1FTBR1C82PKA00002";
        mvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON).content(body(vin)))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON).content(body(vin.toLowerCase())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errors.vin").exists());
    }

    @Test
    void rejectsASeededVinWithA409() throws Exception {
        mvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON).content(body("MS3409B9HE7GZ3X99")))
                .andExpect(status().isConflict());
    }

    @Test
    void reportsEveryInvalidField() throws Exception {
        int nextYear = Year.now().getValue() + 1;
        mvc.perform(post("/api/v1/vehicles").contentType(MediaType.APPLICATION_JSON).content("""
                        {"make":"","model":"X","year":%d,"vin":"short","licensePlate":"P","color":"Red",
                         "status":"Flying","purchaseDate":"2024-01-01","currentMileage":-1}
                        """.formatted(nextYear)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.make").exists())
                .andExpect(jsonPath("$.errors.year").value("must not be after the current year"))
                .andExpect(jsonPath("$.errors.vin").value("must be exactly 17 letters or digits"))
                .andExpect(jsonPath("$.errors.status").value("must be Active, Maintenance or Retired"))
                .andExpect(jsonPath("$.errors.currentMileage").exists());
    }

    /** Same shape the frontend form sends, including fields the API ignores. */
    private static String body(String vin) {
        return """
                {"vehicleId":"","make":"Ford","model":"Transit","year":2024,"vin":"%s","status":"Active",
                 "currentMileage":1200,"lastServiceDate":"2026-01-10","assignedDriver":"Unassigned",
                 "licensePlate":"AB-123-CD","color":"White","purchaseDate":"2024-03-01",
                 "fuelType":"Diesel","transmission":"Manual","notes":""}
                """.formatted(vin);
    }
}
