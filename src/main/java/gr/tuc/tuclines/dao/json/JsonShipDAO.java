package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Πλοία στο {@code ships.json}, μαζί με τις χωρητικότητές τους
 * (π.χ. {@code "seats": {"DECK": 800}, "vehicles": {"CAR": 150}}).
 */
final class JsonShipDAO extends JsonDAO<Ship> implements ShipDAO {

    JsonShipDAO(Path file) {
        super(file);
        load();
    }

    /** Ίδιος κανόνας με το in-memory DAO: πλοίο χωρίς χωρητικότητες δεν αποθηκεύεται. */
    @Override
    protected String entityId(Ship ship) {
        return ship.getShipId();
    }

    @Override
    protected void check(Ship ship) {
        ship.validate();
    }

    @Override
    protected Map<String, Object> toJson(Ship ship) {
        Map<String, Object> seats = new LinkedHashMap<>();
        for (ShipSeatCapacity capacity : ship.getSeatCapacities()) {
            seats.put(capacity.getSeatCategory().name(), capacity.getTotalSeats());
        }
        Map<String, Object> vehicles = new LinkedHashMap<>();
        for (ShipVehicleCapacity capacity : ship.getVehicleCapacities()) {
            vehicles.put(capacity.getVehicleCategory().name(), capacity.getTotalSpots());
        }
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("shipId", ship.getShipId());
        json.put("name", ship.getName());
        json.put("gettingReadyMinutes", ship.getGettingReadyTime().toMinutes());
        json.put("seats", seats);
        json.put("vehicles", vehicles);
        return json;
    }

    @Override
    protected Ship fromJson(Map<String, Object> json) {
        int readyMinutes = integer(json, "gettingReadyMinutes");
        if (readyMinutes < 0) {
            throw new IllegalArgumentException("το 'gettingReadyMinutes' δεν μπορεί να είναι αρνητικό");
        }
        Ship ship = new Ship(text(json, "shipId"), text(json, "name"),
                Duration.ofMinutes(readyMinutes));
        Map<String, Object> seats = object(json.get("seats"), "seats");
        for (String category : seats.keySet()) {
            ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.valueOf(category), integer(seats, category)));
        }
        Map<String, Object> vehicles = object(json.get("vehicles"), "vehicles");
        for (String category : vehicles.keySet()) {
            ship.addVehicleCapacity(
                    new ShipVehicleCapacity(VehicleCategory.valueOf(category), integer(vehicles, category)));
        }
        return ship;
    }
}
