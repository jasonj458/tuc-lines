package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

class SearchAndQueryServicesTest {

    private static final LocalDate DAY = ServiceFixtures.DEPARTURE.toLocalDate();

    private InMemoryDAOFactory daos;
    private String loggedIn;
    private TripSearchServiceImpl search;
    private BookingQueryServiceImpl query;
    private BookingLifecycleService lifecycle;

    @BeforeEach
    void setUp() throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        Route route = daos.getTripDAO().findById("T1").orElseThrow().getRoute();
        daos.getRouteDAO().save("R1", route);
        daos.getUserDAO().save("maria", new Customer("maria", "x", "Μαρία", null, null, null, null));
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));
        search = new TripSearchServiceImpl(daos.getRouteDAO(), daos.getTripDAO());
        query = new BookingQueryServiceImpl(() -> loggedIn, daos.getUserDAO(), daos.getBookingDAO());
        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(),
                new StandardRefundPolicy());
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    private PendingBooking bookFor(String username) throws Exception {
        return lifecycle.createBooking(new BookingRequest("T1", "R1", DAY, username,
                List.of(ServiceFixtures.adult("Επιβάτης", SeatCategory.DECK)), List.of(), null));
    }

    @Test
    void findsTheTripsOfTheDayInDepartureOrder() {
        Route route = daos.getRouteDAO().findById("R1").orElseThrow();
        var early = route.scheduleTrip("T0", ServiceFixtures.DEPARTURE.minusHours(5),
                ServiceFixtures.DEPARTURE.plusHours(4), route.getDefaultShip());
        daos.getTripDAO().save("T0", early);

        assertEquals(List.of("T0", "T1"), search.findTripCodes("CHQ", "PIR", DAY));
    }

    @Test
    void emptyForWrongPortsDateOrCancelledTrips() {
        assertTrue(search.findTripCodes("PIR", "CHQ", DAY).isEmpty());          // αντίθετη κατεύθυνση
        assertTrue(search.findTripCodes("CHQ", "PIR", DAY.plusDays(1)).isEmpty());
        assertTrue(search.findTripCodes(null, "PIR", DAY).isEmpty());
        daos.getTripDAO().findById("T1").orElseThrow().setStatus(TripStatus.CANCELLED);
        assertTrue(search.findTripCodes("CHQ", "PIR", DAY).isEmpty());
    }

    @Test
    void customerSeesOnlyTheirOwnBookingsAndTickets() throws Exception {
        PendingBooking mine = bookFor("maria");
        PendingBooking theirs = bookFor("nikos");

        loggedIn = "maria";
        assertEquals(1, query.myBookings().size());
        assertEquals(mine.bookingCode(), query.myBookings().get(0).getBookingCode());
        assertEquals(1, query.myTickets(mine.bookingCode()).size());
        assertTrue(query.myTickets(theirs.bookingCode()).isEmpty());            // ξένη κράτηση
        assertTrue(query.myTickets("NOPE").isEmpty());                          // άγνωστη κράτηση
    }

    @Test
    void anotherBookingWithTheSameCodeIsNotMine() throws Exception {
        PendingBooking mine = bookFor("maria");
        gr.tuc.tuclines.model.booking.Booking impostor = new gr.tuc.tuclines.model.booking.Booking(
                mine.bookingCode(), daos.getTripDAO().findById("T1").orElseThrow(), ServiceFixtures.NOW,
                ServiceFixtures.NOW.plusMinutes(5));
        daos.getBookingDAO().save(mine.bookingCode(), impostor);     // ίδιος κωδικός, άλλο αντικείμενο

        loggedIn = "maria";
        assertTrue(query.myTickets(mine.bookingCode()).isEmpty());
    }

    @Test
    void noSessionOrUnknownUserSeesNothing() throws Exception {
        PendingBooking mine = bookFor("maria");
        loggedIn = null;
        assertTrue(query.myBookings().isEmpty());
        assertTrue(query.myTickets(mine.bookingCode()).isEmpty());
        loggedIn = "ghost";
        assertTrue(query.myBookings().isEmpty());
    }
}
