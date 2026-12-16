package gr.tuc.tuclines.model.network;

import static gr.tuc.tuclines.model.network.NetworkFixtures.CROSSING;
import static gr.tuc.tuclines.model.network.NetworkFixtures.DEPARTURE;
import static gr.tuc.tuclines.model.network.NetworkFixtures.VALID_FROM;
import static gr.tuc.tuclines.model.network.NetworkFixtures.VALID_TO;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

/**
 * Τα πεδία με πολλαπλότητα [1] στο Σχ. 8.1 δεν δέχονται {@code null}, οι κωδικοί
 * δεν δέχονται κενό κείμενο, και τα διαστήματα ημερομηνιών μένουν έγκυρα.
 */
class NetworkRequiredFieldsTest {

    private static final LocalTime TIME = DEPARTURE.toLocalTime();
    private static final LocalDateTime ARRIVAL = DEPARTURE.plus(CROSSING);

    @Test
    void portRejectsMissingRequiredFields() {
        assertThrows(NullPointerException.class, () -> new Port(null, "Piraeus", "Attica", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> new Port(" ", "Piraeus", "Attica", BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> new Port("PIR", null, "Attica", BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> new Port("PIR", "Piraeus", null, BigDecimal.ONE));
        assertThrows(NullPointerException.class, () -> new Port("PIR", "Piraeus", "Attica", null));

        Port port = NetworkFixtures.port("PIR");
        assertThrows(NullPointerException.class, () -> port.setName(null));
        assertThrows(NullPointerException.class, () -> port.setLocation(null));
        assertThrows(NullPointerException.class, () -> port.setPortFee(null));
    }

    @Test
    void shipAndCapacitiesRejectMissingRequiredFields() {
        Duration ready = Duration.ofHours(1);
        assertThrows(NullPointerException.class, () -> new Ship(null, "Blue Star", ready));
        assertThrows(IllegalArgumentException.class, () -> new Ship("", "Blue Star", ready));
        assertThrows(NullPointerException.class, () -> new Ship("S1", null, ready));
        assertThrows(NullPointerException.class, () -> new Ship("S1", "Blue Star", null));

        Ship ship = NetworkFixtures.bareShip("S1");
        assertThrows(NullPointerException.class, () -> ship.setName(null));
        assertThrows(NullPointerException.class, () -> ship.setGettingReadyTime(null));

        assertThrows(NullPointerException.class, () -> new ShipSeatCapacity(null, 100));
        assertThrows(NullPointerException.class, () -> new ShipSeatCapacity(SeatCategory.DECK, null));
        assertThrows(NullPointerException.class, () -> new ShipVehicleCapacity(null, 40));
        assertThrows(NullPointerException.class, () -> new ShipVehicleCapacity(VehicleCategory.CAR, null));
        assertThrows(NullPointerException.class, () -> new ShipSeatCapacity(SeatCategory.DECK, 1).setTotalSeats(null));
        assertThrows(NullPointerException.class,
                () -> new ShipVehicleCapacity(VehicleCategory.CAR, 1).setTotalSpots(null));
    }

    @Test
    void routeTariffRejectsMissingRequiredFields() {
        BigDecimal price = BigDecimal.TEN;
        assertThrows(NullPointerException.class, () -> new RouteTariff(null, "DECK", Season.HIGH, price, null));
        assertThrows(NullPointerException.class,
                () -> new RouteTariff(TariffCategoryType.SEAT, null, Season.HIGH, price, null));
        assertThrows(IllegalArgumentException.class,
                () -> new RouteTariff(TariffCategoryType.SEAT, " ", Season.HIGH, price, null));
        assertThrows(NullPointerException.class,
                () -> new RouteTariff(TariffCategoryType.SEAT, "DECK", null, price, null));
        assertThrows(NullPointerException.class,
                () -> new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH, null, null));

        RouteTariff tariff = new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH, price, null);
        assertThrows(NullPointerException.class, () -> tariff.setBasePrice(null));
        assertDoesNotThrow(() -> tariff.setResidentDiscountPct(null), "residentDiscountPct is [0..1]");
    }

    @Test
    void routeRejectsMissingRequiredFields() {
        Port dep = NetworkFixtures.port("DEP");
        Port arr = NetworkFixtures.port("ARR");
        Ship ship = NetworkFixtures.bareShip("S1");

        assertThrows(NullPointerException.class,
                () -> new Route(null, TIME, CROSSING, "MON", VALID_FROM, VALID_TO, true, dep, arr, ship));
        assertThrows(IllegalArgumentException.class,
                () -> new Route(" ", TIME, CROSSING, "MON", VALID_FROM, VALID_TO, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", null, CROSSING, "MON", VALID_FROM, VALID_TO, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", TIME, null, "MON", VALID_FROM, VALID_TO, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", TIME, CROSSING, null, VALID_FROM, VALID_TO, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", TIME, CROSSING, "MON", null, VALID_TO, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", TIME, CROSSING, "MON", VALID_FROM, null, true, dep, arr, ship));
        assertThrows(NullPointerException.class,
                () -> new Route("R1", TIME, CROSSING, "MON", VALID_FROM, VALID_TO, null, dep, arr, ship));

        Route route = NetworkFixtures.bareRoute("R1");
        assertThrows(NullPointerException.class, () -> route.setDepartureTime(null));
        assertThrows(NullPointerException.class, () -> route.setDuration(null));
        assertThrows(NullPointerException.class, () -> route.setDaysOfWeek(null));
        assertThrows(NullPointerException.class, () -> route.setValidFrom(null));
        assertThrows(NullPointerException.class, () -> route.setValidTo(null));
        assertThrows(NullPointerException.class, () -> route.setIsActive(null));
    }

    @Test
    void routeValidityPeriodMustNotBeReversed() {
        Port dep = NetworkFixtures.port("DEP");
        Port arr = NetworkFixtures.port("ARR");
        Ship ship = NetworkFixtures.bareShip("S1");
        assertThrows(IllegalArgumentException.class,
                () -> new Route("R1", TIME, CROSSING, "MON", VALID_TO, VALID_FROM, true, dep, arr, ship));
        assertDoesNotThrow(
                () -> new Route("R1", TIME, CROSSING, "MON", VALID_FROM, VALID_FROM, true, dep, arr, ship),
                "a single-day validity period is allowed");

        Route route = NetworkFixtures.bareRoute("R1");
        assertThrows(IllegalArgumentException.class, () -> route.setValidFrom(VALID_TO.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> route.setValidTo(VALID_FROM.minusDays(1)));
        assertEquals(VALID_FROM, route.getValidFrom());
        assertEquals(VALID_TO, route.getValidTo());

        route.setValidityPeriod(VALID_TO.plusDays(1), VALID_TO.plusYears(1));
        assertEquals(VALID_TO.plusDays(1), route.getValidFrom());
        assertEquals(VALID_TO.plusYears(1), route.getValidTo());
    }

    @Test
    void tripKeepsArrivalAfterDeparture() {
        Trip trip = NetworkFixtures.trip(NetworkFixtures.bareRoute("R1"), "T1");

        assertThrows(NullPointerException.class, () -> trip.setDepartureDateTime(null));
        assertThrows(NullPointerException.class, () -> trip.setArrivalDateTime(null));
        assertThrows(NullPointerException.class, () -> trip.setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> trip.setDepartureDateTime(ARRIVAL));
        assertThrows(IllegalArgumentException.class, () -> trip.setArrivalDateTime(DEPARTURE.minusMinutes(1)));
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
        assertEquals(ARRIVAL, trip.getArrivalDateTime());

        LocalDateTime delayed = DEPARTURE.plusHours(12);
        trip.reschedule(delayed, delayed.plus(CROSSING));
        assertEquals(delayed, trip.getDepartureDateTime());
        assertEquals(delayed.plus(CROSSING), trip.getArrivalDateTime());
        assertEquals(DEPARTURE, trip.getOriginalDepartureDateTime());

        assertDoesNotThrow(() -> trip.setActualDepartureTime(null), "actualDepartureTime is [0..1]");
        assertDoesNotThrow(() -> trip.setCancellationReason(null), "cancellationReason is [0..1]");
    }
}
