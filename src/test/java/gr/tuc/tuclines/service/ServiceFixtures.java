package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Μικρό δίκτυο για τα tests των υπηρεσιών: ένα πλοίο με λίγες θέσεις, μία γραμμή
 * Χανιά–Πειραιάς με τιμολόγια υψηλής περιόδου και ένα δρομολόγιο T1 στις 5/7/2027.
 */
final class ServiceFixtures {

    /** "Τώρα" των tests: λίγες μέρες πριν από την αναχώρηση. */
    static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 1, 10, 0);
    static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 7, 5, 21, 0);
    static final BigDecimal PORT_FEE = new BigDecimal("2.00");

    private ServiceFixtures() {
    }

    /** Πλοίο: 3 κατάστρωμα, 2 αριθμημένα καθίσματα, 1 δίκλινη καμπίνα, 1 θέση αυτοκινήτου. */
    static Ship ship() {
        Ship ship = new Ship("S1", "Κρήτη ΙΙ", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 3));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, 2));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_2_BED, 1));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 1));
        return ship;
    }

    /** Γραμμή R1 με τιμές υψηλής περιόδου και μία τιμή χαμηλής για το κατάστρωμα. */
    static Route route() {
        Port chania = new Port("CHQ", "Σούδα", "Χανιά", PORT_FEE);
        Port piraeus = new Port("PIR", "Πειραιάς", "Αττική", PORT_FEE);
        Route route = new Route("R1", LocalTime.of(21, 0), Duration.ofHours(9), "MON,FRI",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, chania, piraeus, ship());
        route.addRouteTariff(seat("DECK", Season.HIGH, "40.00"));
        route.addRouteTariff(seat("NUMBERED_SEAT", Season.HIGH, "50.00"));
        route.addRouteTariff(seat("CABIN_2_BED", Season.HIGH, "120.00"));
        route.addRouteTariff(seat("DECK", Season.LOW, "30.00"));
        route.addRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, "CAR", Season.HIGH,
                new BigDecimal("60.00"), null));
        return route;
    }

    private static RouteTariff seat(String category, Season season, String price) {
        return new RouteTariff(TariffCategoryType.SEAT, category, season, new BigDecimal(price), null);
    }

    /** DAO με το δρομολόγιο T1 της γραμμής R1. */
    static InMemoryDAOFactory daos() {
        InMemoryDAOFactory daos = new InMemoryDAOFactory();
        Route route = route();
        Trip trip = route.scheduleTrip("T1", DEPARTURE, DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getTripDAO().save("T1", trip);
        return daos;
    }

    static PassengerRequest adult(String name, SeatCategory seat) {
        return passenger(name, PassengerCategory.ADULT, seat);
    }

    static PassengerRequest passenger(String name, PassengerCategory category, SeatCategory seat) {
        LocalDate born = LocalDate.of(1990, 1, 1);
        if (category == PassengerCategory.CHILD) {
            born = LocalDate.of(2019, 1, 1);        // 8 ετών
        } else if (category == PassengerCategory.INFANT) {
            born = LocalDate.of(2025, 1, 1);        // 2 ετών
        }
        String proof = category.requiresDiscountDocument() ? "TEST-123" : null;
        return new PassengerRequest(name, born, category, seat, proof, null);
    }
}
