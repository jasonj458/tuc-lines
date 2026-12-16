package gr.tuc.tuclines.dao.memory;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.booking.Booking;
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
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.Customer;

/**
 * Έλεγχοι του in-memory DAO factory χωρίς αρχεία και χωρίς server.
 */
class InMemoryDAOFactoryTest {

    private final InMemoryDAOFactory factory = new InMemoryDAOFactory();

    private static Port port(String code) {
        return new Port(code, null, null, null);
    }

    private static Ship ship(String id) {
        Ship ship = new Ship(id, null, null);
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        return ship;
    }

    private static Route route(String code) {
        Route route = new Route(code, null, null, null, null, null, Boolean.TRUE,
                port("DEP"), port("ARR"), ship("S1"));
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH,
                BigDecimal.ONE, null));
        return route;
    }

    private static Trip trip(String code) {
        return trip(code, "R1", null);
    }

    private static Trip trip(String code, String routeCode, LocalDate departureDate) {
        return route(routeCode).scheduleTrip(code,
                departureDate == null ? null : departureDate.atTime(21, 0), null, ship("S1"));
    }

    @Test
    void providesEveryDao() {
        assertNotNull(factory.getPortDAO());
        assertNotNull(factory.getShipDAO());
        assertNotNull(factory.getRouteDAO());
        assertNotNull(factory.getTripDAO());
        assertNotNull(factory.getBookingDAO());
        assertNotNull(factory.getUserDAO());
        assertNotNull(factory.getAgencyDAO());
        assertNotNull(factory.getAgencyRequestDAO());
        assertNotNull(factory.getNotificationDAO());
        assertNotNull(factory.getPendingServiceCallDAO());
    }

    @Test
    void returnsTheSameDaoInstanceOnEveryCall() {
        assertSame(factory.getPortDAO(), factory.getPortDAO());
        assertSame(factory.getShipDAO(), factory.getShipDAO());
        assertSame(factory.getRouteDAO(), factory.getRouteDAO());
        assertSame(factory.getTripDAO(), factory.getTripDAO());
        assertSame(factory.getBookingDAO(), factory.getBookingDAO());
        assertSame(factory.getUserDAO(), factory.getUserDAO());
        assertSame(factory.getAgencyDAO(), factory.getAgencyDAO());
        assertSame(factory.getAgencyRequestDAO(), factory.getAgencyRequestDAO());
        assertSame(factory.getNotificationDAO(), factory.getNotificationDAO());
        assertSame(factory.getPendingServiceCallDAO(), factory.getPendingServiceCallDAO());
    }

    @Test
    void portDaoStoresFindsAndDeletes() {
        Port port = port("PIR");

        factory.getPortDAO().save("PIR", port);

        assertSame(port, factory.getPortDAO().findById("PIR").orElseThrow());
        assertEquals(List.of(port), factory.getPortDAO().findAll());

        factory.getPortDAO().delete("PIR");

        assertTrue(factory.getPortDAO().findById("PIR").isEmpty());
        assertTrue(factory.getPortDAO().findAll().isEmpty());
    }

    @Test
    void saveReplacesTheEntityWithTheSameKey() {
        Port first = port("PIR");
        Port second = port("PIR");

        factory.getPortDAO().save("HER", first);
        factory.getPortDAO().save("HER", second);

        assertSame(second, factory.getPortDAO().findById("HER").orElseThrow());
        assertEquals(1, factory.getPortDAO().findAll().size());
    }

    @Test
    void findAllReturnsAnImmutableSnapshot() {
        factory.getPortDAO().save("PIR", port("PIR"));
        List<Port> snapshot = factory.getPortDAO().findAll();

        factory.getPortDAO().save("HER", port("PIR"));

        assertEquals(1, snapshot.size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(port("PIR")));
    }

    @Test
    void deletingAMissingKeyIsIgnored() {
        assertDoesNotThrow(() -> factory.getPortDAO().delete("missing"));
    }

    @Test
    void rejectsNullKeysAndEntities() {
        assertThrows(NullPointerException.class, () -> factory.getPortDAO().findById(null));
        assertThrows(NullPointerException.class, () -> factory.getPortDAO().delete(null));
        assertThrows(NullPointerException.class, () -> factory.getPortDAO().save(null, port("PIR")));
        assertThrows(NullPointerException.class, () -> factory.getPortDAO().save("PIR", null));
    }

    @Test
    void storesEveryEntityType() {
        factory.getShipDAO().save("S1", ship("S1"));
        factory.getRouteDAO().save("R1", route("R1"));
        factory.getTripDAO().save("T1", trip("T1"));
        factory.getBookingDAO().save("B1", new Booking());
        factory.getUserDAO().save("u1", new Customer());
        factory.getAgencyDAO().save("A1", new Agency());
        factory.getAgencyRequestDAO().save("Q1", new AgencyRequest());
        factory.getNotificationDAO().save("N1", new Notification());
        factory.getPendingServiceCallDAO().save("C1", new PendingServiceCall());

        assertEquals(1, factory.getShipDAO().findAll().size());
        assertEquals(1, factory.getRouteDAO().findAll().size());
        assertEquals(1, factory.getTripDAO().findAll().size());
        assertEquals(1, factory.getBookingDAO().findAll().size());
        assertEquals(1, factory.getUserDAO().findAll().size());
        assertEquals(1, factory.getAgencyDAO().findAll().size());
        assertEquals(1, factory.getAgencyRequestDAO().findAll().size());
        assertEquals(1, factory.getNotificationDAO().findAll().size());
        assertEquals(1, factory.getPendingServiceCallDAO().findAll().size());
    }

    @Test
    void shipDaoRejectsShipWithoutRequiredCapacities() {
        Ship ship = new Ship("S1", null, null);

        assertThrows(IllegalStateException.class, () -> factory.getShipDAO().save("S1", ship));

        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        assertThrows(IllegalStateException.class, () -> factory.getShipDAO().save("S1", ship));

        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        assertDoesNotThrow(() -> factory.getShipDAO().save("S1", ship));
        assertSame(ship, factory.getShipDAO().findById("S1").orElseThrow());
    }

    @Test
    void routeDaoRejectsRouteWithoutTariff() {
        Route route = new Route("R1", null, null, null, null, null, Boolean.TRUE,
                port("DEP"), port("ARR"), ship("S1"));

        assertThrows(IllegalStateException.class, () -> factory.getRouteDAO().save("R1", route));

        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH,
                BigDecimal.ONE, null));
        assertDoesNotThrow(() -> factory.getRouteDAO().save("R1", route));
        assertSame(route, factory.getRouteDAO().findById("R1").orElseThrow());
    }

    @Test
    void factoriesHaveIndependentStores() {
        InMemoryDAOFactory other = new InMemoryDAOFactory();
        factory.getPortDAO().save("PIR", port("PIR"));

        assertTrue(other.getPortDAO().findAll().isEmpty());
    }

    @Test
    void tripRouteAndDateQueryRejectsNullArguments() {
        assertThrows(NullPointerException.class,
                () -> factory.getTripDAO().findByRouteAndDate(null, LocalDate.of(2027, 7, 5)));
        assertThrows(NullPointerException.class,
                () -> factory.getTripDAO().findByRouteAndDate("R1", null));
    }

    @Test
    void routeQueryTracksUpdatesAndDeletes() {
        var trips = new InMemoryDAOFactory().getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        var trip = trip("T1", "R1", day);
        trips.save("T1", trip);
        trips.save("T2", trip("T2", "R2", day));
        trips.save("T3", trip("T3", "R1", day.plusDays(1)));

        assertEquals(List.of(trip), trips.findByRouteAndDate("R1", day));

        trips.delete("T2");
        var nextDay = day.plusDays(1);
        var updated = trip("T1", "R2", nextDay);
        trips.save("T1", updated);
        assertEquals(List.of(updated), trips.findByRouteAndDate("R2", nextDay));

        trips.delete("T1");
        assertTrue(trips.findByRouteAndDate("R2", nextDay).isEmpty());
    }

    @Test
    void deletingTripDetachesItFromItsRoute() {
        var dao = factory.getTripDAO();
        var trip = trip("T1", "R1", LocalDate.of(2027, 7, 5));
        Route route = trip.getRoute();
        dao.save("T1", trip);

        assertTrue(route.getTrips().contains(trip));

        dao.delete("T1");

        assertTrue(route.getTrips().isEmpty());
        assertSame(route, trip.getRoute());
        assertTrue(dao.findById("T1").isEmpty());
    }

    @Test
    void replacingTripDetachesThePreviousInstance() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        var previous = trip("T1", "R1", day);
        Route previousRoute = previous.getRoute();
        dao.save("T1", previous);

        var replacement = trip("T1", "R2", day);
        Route replacementRoute = replacement.getRoute();
        dao.save("T1", replacement);

        assertTrue(previousRoute.getTrips().isEmpty());
        assertSame(previousRoute, previous.getRoute());
        assertSame(replacement, dao.findById("T1").orElseThrow());
        assertEquals(1, replacementRoute.getTrips().size());
        assertSame(replacement, replacementRoute.getTrips().get(0));
    }

    @Test
    void savingSameTripInstanceAgainKeepsItsRouteLink() {
        var dao = factory.getTripDAO();
        var trip = trip("T1", "R1", LocalDate.of(2027, 7, 5));
        Route route = trip.getRoute();
        dao.save("T1", trip);

        dao.save("T1", trip);

        assertSame(route, trip.getRoute());
        assertEquals(1, route.getTrips().size());
        assertSame(trip, dao.findById("T1").orElseThrow());
    }

    @Test
    void populatedTripSavedThroughInterfaceIsSearchableByRouteAndDate() {
        var day = LocalDate.of(2027, 7, 6);
        TripDAO trips = factory.getTripDAO();
        var trip = trip("T1", "CHQ-PIR", day);

        trips.save("T1", trip);

        assertEquals(List.of(trip), trips.findByRouteAndDate("CHQ-PIR", day));
    }

    @Test
    void tripFieldChangesAreReflectedInRouteDateQueries() {
        var day = LocalDate.of(2027, 7, 7);
        var trips = factory.getTripDAO();
        var trip = trip("T1", "R1", day);
        trips.save("T1", trip);

        trip.setDepartureDateTime(day.plusDays(1).atTime(21, 0));
        assertTrue(trips.findByRouteAndDate("R1", day).isEmpty());
        assertEquals(List.of(trip), trips.findByRouteAndDate("R1", day.plusDays(1)));
    }

    @Test
    void unpopulatedTripSavedThroughInterfaceIsNotSearchableByRouteAndDate() {
        var trips = new InMemoryDAOFactory().getTripDAO();
        trips.save("T1", trip("T1"));
        assertEquals(1, trips.findAll().size());
        assertTrue(trips.findByRouteAndDate("R1", LocalDate.of(2027, 7, 5)).isEmpty());
    }

    @Test
    void missingDeleteAndBlankKeyDoNotChangeExistingRecords() {
        var dao = factory.getTripDAO();
        var trip = trip("T");
        dao.save("T", trip);
        dao.delete("missing");
        assertThrows(IllegalArgumentException.class, () -> dao.save(" ", trip("X")));
        assertEquals(List.of(trip), dao.findAll());
    }

    @Test
    void parallelWritesAndSnapshotsRetainAllKeys() {
        var dao = factory.getTripDAO();
        java.util.stream.IntStream.range(0, 250).parallel().forEach(i -> {
            dao.save("T" + i, trip("T" + i));
            dao.findAll();
        });
        assertEquals(250, dao.findAll().size());
    }

    // Κύκλος ζωής δρομολογίου: το TripDAO είναι η πηγή αλήθειας και το Route.getTrips() την ακολουθεί.

    private static void assertRouteViewMatchesDao(TripDAO dao, Route route, LocalDate day) {
        List<Trip> fromRoute = route.getTrips().stream()
                .filter(trip -> trip.getDepartureDateTime() != null
                        && day.equals(trip.getDepartureDateTime().toLocalDate()))
                .toList();
        assertEquals(dao.findByRouteAndDate(route.getRouteCode(), day), fromRoute);
    }

    @Test
    void scheduledButUnsavedTripIsInvisibleEverywhere() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        Route route = route("R1");

        route.scheduleTrip("T1", day.atTime(21, 0), null, ship("S1"));

        assertTrue(route.getTrips().isEmpty());
        assertTrue(dao.findByRouteAndDate("R1", day).isEmpty());
        assertRouteViewMatchesDao(dao, route, day);
    }

    @Test
    void savingScheduledTripListsItOnItsRoute() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        Route route = route("R1");
        Trip trip = route.scheduleTrip("T1", day.atTime(21, 0), null, ship("S1"));

        dao.save("T1", trip);

        assertEquals(List.of(trip), route.getTrips());
        assertEquals(List.of(trip), dao.findByRouteAndDate("R1", day));
    }

    @Test
    void deletedTripReturnsToItsRouteWhenSavedAgain() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        Route route = route("R1");
        Trip trip = route.scheduleTrip("T1", day.atTime(21, 0), null, ship("S1"));
        dao.save("T1", trip);

        dao.delete("T1");
        assertTrue(route.getTrips().isEmpty());
        assertRouteViewMatchesDao(dao, route, day);

        dao.save("T1", trip);
        assertEquals(List.of(trip), route.getTrips());
        assertRouteViewMatchesDao(dao, route, day);
    }

    @Test
    void routeViewAndDaoQueryAgreeAcrossLifecycle() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        Route route = route("R1");
        Trip first = route.scheduleTrip("T1", day.atTime(9, 0), null, ship("S1"));
        Trip second = route.scheduleTrip("T2", day.atTime(21, 0), null, ship("S1"));
        Trip nextDay = route.scheduleTrip("T3", day.plusDays(1).atTime(9, 0), null, ship("S1"));
        route.scheduleTrip("T4", day.atTime(12, 0), null, ship("S1"));

        dao.save("T1", first);
        dao.save("T2", second);
        dao.save("T3", nextDay);
        assertRouteViewMatchesDao(dao, route, day);
        assertRouteViewMatchesDao(dao, route, day.plusDays(1));
        assertEquals(List.of(first, second), dao.findByRouteAndDate("R1", day));

        dao.delete("T1");
        assertRouteViewMatchesDao(dao, route, day);
        assertEquals(List.of(second), dao.findByRouteAndDate("R1", day));
    }

    @Test
    void savingSecondInstanceWithSameCodeOnSameRouteIsRejected() {
        var dao = factory.getTripDAO();
        Route route = route("R1");
        Trip first = route.scheduleTrip("T1", null, null, ship("S1"));
        Trip second = route.scheduleTrip("T1", null, null, ship("S1"));
        dao.save("T1", first);

        assertThrows(IllegalArgumentException.class, () -> dao.save("OTHER", second));

        assertEquals(List.of(first), route.getTrips());
        assertEquals(List.of(first), dao.findAll());
    }

    @Test
    void rejectedReplacementKeepsPreviousRecordOnItsRoute() {
        var dao = factory.getTripDAO();
        Route route = route("R1");
        Trip kept = route.scheduleTrip("T1", null, null, ship("S1"));
        Trip clash = route.scheduleTrip("T1", null, null, ship("S1"));
        dao.save("K1", kept);
        Trip previous = route("R2").scheduleTrip("T2", null, null, ship("S1"));
        dao.save("K2", previous);

        assertThrows(IllegalArgumentException.class, () -> dao.save("K2", clash));

        assertSame(previous, dao.findById("K2").orElseThrow());
        assertEquals(List.of(previous), previous.getRoute().getTrips());
        assertEquals(List.of(kept), route.getTrips());
    }

    @Test
    void sameTripStoredUnderTwoKeysStaysOnRouteUntilBothAreDeleted() {
        var dao = factory.getTripDAO();
        Route route = route("R1");
        Trip trip = route.scheduleTrip("T1", null, null, ship("S1"));
        dao.save("T1", trip);
        dao.save("ALIAS", trip);

        dao.delete("ALIAS");
        assertEquals(List.of(trip), route.getTrips());

        dao.delete("T1");
        assertTrue(route.getTrips().isEmpty());
    }
}
