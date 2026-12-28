package com.fleet.seed;

import static com.fleet.common.dynamodb.FleetTable.*;

import com.fleet.assignment.AssignmentItem;
import com.fleet.common.dynamodb.Counters;
import com.fleet.common.dynamodb.DynamoDbProperties;
import com.fleet.common.dynamodb.TableItem;
import com.fleet.driver.DriverItem;
import com.fleet.fuel.FuelRecordItem;
import com.fleet.maintenance.MaintenanceRecordItem;
import com.fleet.vehicle.VehicleItem;
import com.fleet.vehicle.VehicleRepository;
import com.fleet.vehicle.VehicleService;
import com.fleet.vehicle.VinLockItem;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Loads the demo fleet (vehicles, drivers, assignments, maintenance, fuel) from {@code resources/seed}
 * into an empty table. Runs once per table: a marker item records that seeding happened.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "fleet.seed.enabled", havingValue = "true")
class FleetSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FleetSeeder.class);
    private static final Map<String, AttributeValue> MARKER =
            Map.of(PK, AttributeValue.fromS("SEED"), SK, AttributeValue.fromS("v1"));

    private final DynamoDbClient client;
    private final DynamoDbEnhancedClient enhanced;
    private final Counters counters;
    private final JsonMapper json;
    private final Clock clock;
    private final String table;

    FleetSeeder(DynamoDbClient client, DynamoDbEnhancedClient enhanced, Counters counters, JsonMapper json,
                Clock clock, DynamoDbProperties props) {
        this.client = client;
        this.enhanced = enhanced;
        this.counters = counters;
        this.json = json;
        this.clock = clock;
        this.table = props.tableName();
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        if (client.getItem(r -> r.tableName(table).key(MARKER).consistentRead(true)).hasItem()) {
            return;
        }
        var vehicles = read("vehicles.json", new TypeReference<List<SeedData.Vehicle>>() {});
        var drivers = read("drivers.json", new TypeReference<List<SeedData.Driver>>() {});
        var assignments = read("assignments.json", new TypeReference<List<SeedData.Assignment>>() {});
        var maintenance = read("maintenance.json", new TypeReference<List<SeedData.Maintenance>>() {});
        var fuel = read("fuel.json", new TypeReference<List<SeedData.Fuel>>() {});

        Map<String, SeedData.Assignment> openByVehicle = assignments.stream()
                .filter(a -> a.endDate() == null)
                .collect(Collectors.toMap(SeedData.Assignment::vehicleId, Function.identity()));

        Instant now = Instant.now(clock);
        var vehicleItems = vehicles.stream().map(v -> vehicle(v, openByVehicle.get(v.vehicleId()), now)).toList();
        put(VehicleItem.class, vehicleItems);
        put(VinLockItem.class, vehicleItems.stream().map(VehicleRepository::vinLock).toList());
        put(DriverItem.class, drivers.stream().map(FleetSeeder::driver).toList());
        put(AssignmentItem.class, assignments.stream().map(FleetSeeder::assignment).toList());
        put(MaintenanceRecordItem.class, maintenance.stream().map(FleetSeeder::maintenance).toList());
        put(FuelRecordItem.class, fuel.stream().map(FleetSeeder::fuel).toList());

        counters.ensureAtLeast(VehicleService.COUNTER_NAME, maxNumber(vehicles.stream().map(SeedData.Vehicle::vehicleId).toList()));
        client.putItem(r -> r.tableName(table).item(MARKER));
        log.info("Seeded {} vehicles, {} drivers, {} assignments, {} maintenance and {} fuel records",
                vehicles.size(), drivers.size(), assignments.size(), maintenance.size(), fuel.size());
    }

    private <T> List<T> read(String file, TypeReference<List<T>> type) throws IOException {
        try (InputStream in = new ClassPathResource("seed/" + file).getInputStream()) {
            return json.readValue(in, type);
        }
    }

    private <T extends TableItem> void put(Class<T> type, List<T> items) {
        var mapped = enhanced.table(table, TableSchema.fromBean(type));
        items.forEach(mapped::putItem);
    }

    static long maxNumber(List<String> ids) {
        return ids.stream().mapToLong(id -> Long.parseLong(id.substring(id.indexOf('-') + 1))).max().orElse(0);
    }

    private static VehicleItem vehicle(SeedData.Vehicle v, SeedData.Assignment current, Instant now) {
        var item = new VehicleItem();
        item.setVehicleId(v.vehicleId());
        item.setMake(v.make());
        item.setModel(v.model());
        item.setYear(v.year());
        item.setVin(v.vin());
        item.setStatus(v.status());
        item.setCurrentMileage(v.currentMileage());
        item.setLastServiceDate(v.lastServiceDate());
        item.setCreatedAt(now);
        if (current != null) {
            item.setCurrentDriverId(current.driverId());
            item.setCurrentDriverName(current.driverName());
        }
        VehicleRepository.assignKeys(item);
        return item;
    }

    private static DriverItem driver(SeedData.Driver d) {
        var item = new DriverItem();
        item.setPk(driverPk(d.driverId()));
        item.setSk(META);
        item.setGsi1Pk(ALL_DRIVERS);
        item.setGsi1Sk(d.lastName() + "#" + d.driverId());
        item.setEntityType("Driver");
        item.setDriverId(d.driverId());
        item.setFirstName(d.firstName());
        item.setLastName(d.lastName());
        item.setLicenseNumber(d.licenseNumber());
        item.setPhone(d.phone());
        item.setEmail(d.email());
        item.setStatus(d.status());
        return item;
    }

    private static AssignmentItem assignment(SeedData.Assignment a) {
        var item = new AssignmentItem();
        item.setPk(vehiclePk(a.vehicleId()));
        item.setSk("ASSIGN#" + a.startDate() + "#" + a.assignmentId());
        item.setGsi1Pk(driverPk(a.driverId()));
        item.setGsi1Sk("ASSIGN#" + a.startDate());
        item.setEntityType("Assignment");
        item.setAssignmentId(a.assignmentId());
        item.setVehicleId(a.vehicleId());
        item.setDriverId(a.driverId());
        item.setDriverName(a.driverName());
        item.setStartDate(a.startDate());
        item.setEndDate(a.endDate());
        return item;
    }

    private static MaintenanceRecordItem maintenance(SeedData.Maintenance m) {
        var item = new MaintenanceRecordItem();
        item.setPk(vehiclePk(m.vehicleId()));
        item.setSk("MAINT#" + m.date() + "#" + m.recordId());
        item.setGsi2Pk(ALL_MAINTENANCE);
        item.setGsi2Sk(m.date() + "#" + m.recordId());
        item.setEntityType("MaintenanceRecord");
        item.setRecordId(m.recordId());
        item.setVehicleId(m.vehicleId());
        item.setDate(m.date());
        item.setServiceType(m.serviceType());
        item.setCost(m.cost());
        item.setMileage(m.mileage());
        item.setTechnicianNotes(m.technicianNotes());
        return item;
    }

    private static FuelRecordItem fuel(SeedData.Fuel f) {
        var item = new FuelRecordItem();
        item.setPk(vehiclePk(f.vehicleId()));
        item.setSk("FUEL#" + f.date() + "#" + f.recordId());
        item.setEntityType("FuelRecord");
        item.setRecordId(f.recordId());
        item.setVehicleId(f.vehicleId());
        item.setDate(f.date());
        item.setGallons(f.gallons());
        item.setCost(f.cost());
        item.setMileage(f.mileage());
        item.setLocation(f.location());
        return item;
    }
}
