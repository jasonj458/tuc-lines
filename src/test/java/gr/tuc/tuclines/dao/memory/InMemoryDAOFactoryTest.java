package gr.tuc.tuclines.dao.memory;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingFixtures;
import gr.tuc.tuclines.model.network.NetworkFixtures;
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
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;

/**
 * Έλεγχοι του in-memory DAO factory χωρίς αρχεία και χωρίς server.
 */
class InMemoryDAOFactoryTest {

    private final InMemoryDAOFactory factory = new InMemoryDAOFactory();

    private static Port port(String code) {
        return NetworkFixtures.port(code);
    }

    private static Ship ship(String id) {
        return NetworkFixtures.ship(id);
    }

    private static Route route(String code) {
        return NetworkFixtures.route(code);
    }

    private static Trip trip(String code) {
        return NetworkFixtures.trip(route("R1"), code);
    }

    private static Trip trip(String code, String routeCode, LocalDate departureDate) {
        return NetworkFixtures.trip(route(routeCode), code, departureDate.atTime(21, 0));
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
        factory.getBookingDAO().save("B1", BookingFixtures.booking("B1"));
        factory.getUserDAO().save("u1", new Customer("u1", null, null, null, null, null, null));
        factory.getAgencyDAO().save("A1", new Agency("A1", null, null, null, null, null,
                new AgencyWallet(null, null)));
        factory.getAgencyRequestDAO().save("Q1", new AgencyRequest("Q1", null, null, null, null));
        factory.getNotificationDAO().save("N1",
                new Notification("N1", ChannelType.EMAIL, "message", NotificationStatus.PENDING));
        factory.getPendingServiceCallDAO().save("C1", new PendingServiceCall("C1",
                ExternalService.WEATHER_SERVICE, "FETCH", "{}", 0,
                LocalDateTime.of(2027, 7, 6, 14, 0), ServiceCallStatus.PENDING));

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
    void deletingOrReplacingBookingDetachesOwnerAssociation() {
        Customer customer = new Customer("u1", null, null, null, null, null, null);
        Booking stored = BookingFixtures.booking("B1");
        customer.addBooking(stored);
        factory.getBookingDAO().save("B1", stored);

        factory.getBookingDAO().delete("B1");
        assertEquals(0, customer.getBookings().size());
        assertEquals(null, stored.getCustomer());

        factory.getBookingDAO().save("B1", stored);
        customer.addBooking(stored);
        Booking replacement = BookingFixtures.booking("B1");
        factory.getBookingDAO().save("B1", replacement);

        assertEquals(0, customer.getBookings().size());
        assertEquals(null, stored.getCustomer());
        assertSame(replacement, factory.getBookingDAO().findById("B1").orElseThrow());
    }

    @Test
    void deletingOneKeyDoesNotDetachBookingStillStoredUnderAnotherKey() {
        Customer customer = new Customer("u1", null, null, null, null, null, null);
        Booking booking = BookingFixtures.booking("B1");
        customer.addBooking(booking);
        factory.getBookingDAO().save("B1", booking);
        factory.getBookingDAO().save("ALIAS", booking);

        factory.getBookingDAO().delete("ALIAS");

        assertSame(booking, factory.getBookingDAO().findById("B1").orElseThrow());
        assertEquals(1, customer.getBookings().size());
        assertSame(booking, customer.getBookings().get(0));
        assertSame(customer, booking.getCustomer());
    }

    @Test
    void shipDaoRejectsShipWithoutRequiredCapacities() {
        Ship ship = NetworkFixtures.bareShip("S1");

        assertThrows(IllegalStateException.class, () -> factory.getShipDAO().save("S1", ship));

        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        assertThrows(IllegalStateException.class, () -> factory.getShipDAO().save("S1", ship));

        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        assertDoesNotThrow(() -> factory.getShipDAO().save("S1", ship));
        assertSame(ship, factory.getShipDAO().findById("S1").orElseThrow());
    }

    @Test
    void routeDaoRejectsRouteWithoutTariff() {
        Route route = NetworkFixtures.bareRoute("R1", ship("S1"));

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
        trips.delete("T1");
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
    void savingAnotherTripWithAnExistingCodeIsRejected() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        var first = trip("T1", "R1", day);
        dao.save("T1", first);

        var sameRouteCode = trip("T1", "R1", day);
        var otherRoute = trip("T1", "R2", day);

        assertThrows(IllegalStateException.class, () -> dao.save("T1", sameRouteCode));
        assertThrows(IllegalStateException.class, () -> dao.save("T1", otherRoute));
        assertSame(first, dao.findById("T1").orElseThrow());
        assertEquals(List.of(first), dao.findAll());
        assertEquals(List.of(first), first.getRoute().getTrips());
    }

    @Test
    void tripCodeCanBeReusedAfterDelete() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        dao.save("T1", trip("T1", "R1", day));
        dao.delete("T1");

        var replacement = trip("T1", "R2", day);
        dao.save("T1", replacement);

        assertSame(replacement, dao.findById("T1").orElseThrow());
    }

    @Test
    void savingTripUnderAKeyOtherThanItsCodeIsRejected() {
        var dao = factory.getTripDAO();
        var trip = trip("T1", "R1", LocalDate.of(2027, 7, 5));

        assertThrows(IllegalArgumentException.class, () -> dao.save("T2", trip));
        assertTrue(dao.findAll().isEmpty());

        dao.save("T1", trip);
        assertThrows(IllegalArgumentException.class, () -> dao.save("T9", trip));
        assertEquals(List.of(trip), dao.findAll());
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

        var delayed = day.plusDays(1).atTime(21, 0);
        trip.reschedule(delayed, delayed.plusHours(9));
        assertTrue(trips.findByRouteAndDate("R1", day).isEmpty());
        assertEquals(List.of(trip), trips.findByRouteAndDate("R1", day.plusDays(1)));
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

    @Test
    void resavingDeletedTripRestoresRouteMembership() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        var trip = trip("T1", "R1", day);
        Route route = trip.getRoute();
        dao.save("T1", trip);

        dao.delete("T1");
        assertTrue(route.getTrips().isEmpty());

        dao.save("T1", trip);

        assertEquals(List.of(trip), dao.findByRouteAndDate("R1", day));
        assertEquals(List.of(trip), route.getTrips());
    }

    @Test
    void rejectingDuplicateTripDetachesItFromSecondRoute() {
        var dao = factory.getTripDAO();
        var day = LocalDate.of(2027, 7, 5);
        var first = trip("T1", "R1", day);
        dao.save("T1", first);

        var duplicate = trip("T1", "R2", day);
        Route secondRoute = duplicate.getRoute();
        assertEquals(1, secondRoute.getTrips().size());

        assertThrows(IllegalStateException.class, () -> dao.save("T1", duplicate));

        assertTrue(secondRoute.getTrips().isEmpty());
        assertEquals(List.of(first), first.getRoute().getTrips());
    }
}
