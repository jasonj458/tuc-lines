package gr.tuc.tuclines.model.network;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Έγκυρα αντικείμενα του δικτύου για τα tests. Όλα τα υποχρεωτικά πεδία ([1])
 * έχουν τιμή, ώστε κάθε test να αλλάζει μόνο ό,τι το ενδιαφέρει.
 */
public final class NetworkFixtures {

    public static final LocalDate VALID_FROM = LocalDate.of(2027, 1, 1);
    public static final LocalDate VALID_TO = LocalDate.of(2027, 12, 31);
    public static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 7, 5, 21, 0);
    public static final Duration CROSSING = Duration.ofHours(9);

    private NetworkFixtures() {
    }

    public static Port port(String code) {
        return new Port(code, "Port " + code, "Location " + code, BigDecimal.ONE);
    }

    /** Πλοίο χωρίς χωρητικότητες. */
    public static Ship bareShip(String id) {
        return new Ship(id, "Ship " + id, Duration.ofHours(1));
    }

    /** Πλοίο με μία χωρητικότητα θέσεων και μία οχημάτων, όπως ζητά το DAO. */
    public static Ship ship(String id) {
        Ship ship = bareShip(id);
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        return ship;
    }

    /** Γραμμή χωρίς τιμολόγια. */
    public static Route bareRoute(String code, Ship defaultShip) {
        return new Route(code, DEPARTURE.toLocalTime(), CROSSING, "MON,FRI", VALID_FROM, VALID_TO, Boolean.TRUE,
                port("DEP"), port("ARR"), defaultShip);
    }

    public static Route bareRoute(String code) {
        return bareRoute(code, bareShip("S1"));
    }

    /** Γραμμή με ένα τιμολόγιο, όπως ζητά το DAO. */
    public static Route route(String code) {
        Route route = bareRoute(code, ship("S1"));
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH, BigDecimal.ONE, null));
        return route;
    }

    public static Trip trip(Route route, String code, LocalDateTime departure) {
        return route.scheduleTrip(code, departure, departure.plus(CROSSING), route.getDefaultShip());
    }

    public static Trip trip(Route route, String code) {
        return trip(route, code, DEPARTURE);
    }
}
