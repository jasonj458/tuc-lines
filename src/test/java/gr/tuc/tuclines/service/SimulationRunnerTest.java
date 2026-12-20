package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.integration.fake.FakeScenarioService;
import gr.tuc.tuclines.integration.fake.FakeWeatherService;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * S1: αναπαραγώγιμο σενάριο. Το δρομολόγιο T1 φεύγει 5/7/2027 21:00 και φτάνει 06:00 την επομένη.
 * Η προσομοίωση ξεκινά 10:00, υπάρχει μία κράτηση που δεν πληρώθηκε και ένα απαγορευτικό 20:00-22:00.
 */
class SimulationRunnerTest {

    private static final LocalDateTime START = LocalDateTime.of(2027, 7, 5, 10, 0);
    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 7, 5, 21, 0);

    private InMemoryDAOFactory daos;
    private Trip trip;
    private FakeScenarioService scenarios;
    private FakeWeatherService weatherFeed;
    private SimulationRunner runner;
    private BookingLifecycleService lifecycle;

    @BeforeEach
    void setUp() throws Exception {
        daos = ServiceFixtures.daos();
        trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));

        SystemConfig config = new SystemConfig(5, 3, 30);
        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(), new StandardRefundPolicy());
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.IN_APP, new SimulatedChannel()));
        notifier.watch(daos.getTripDAO());
        WeatherDisruptionService weather = new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier, lifecycle, config);

        WeatherBulletin ban = new WeatherBulletin("W1", "CHQ", LocalDateTime.of(2027, 7, 5, 18, 30),
                WeatherBulletinKind.SAILING_BAN, DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null, null);
        weatherFeed = new FakeWeatherService(List.of(ban), WeatherBulletin::getIssuedAt);
        scenarios = new FakeScenarioService();
        runner = new SimulationRunner(scenarios, weatherFeed, weather, lifecycle, daos.getTripDAO(), config);
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void scenarioStartsAtTheGivenTimeOnTheSharedClock() throws Exception {
        runner.start("S1", LocalDate.of(2027, 7, 5), START);

        assertEquals("S1", scenarios.selectedScenario());
        assertEquals(START, SystemClock.getInstance().now());
        runner.step();
        assertEquals(START.plusHours(1), SystemClock.getInstance().now());     // το GUI διαβάζει το ίδιο ρολόι
    }

    @Test
    void stepBeforeStartIsRejected() {
        assertThrows(IllegalStateException.class, () -> runner.step());
    }

    @Test
    void unpaidBookingExpiresAfterTheFirstHour() throws Exception {
        runner.start("S1", null, START);
        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", START.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult("Νίκος", SeatCategory.DECK)), List.of(), null));

        List<String> events = runner.step();

        assertTrue(events.contains("Έληξε η κράτηση " + pending.bookingCode()));
        assertEquals(BookingStatus.EXPIRED,
                daos.getBookingDAO().findById(pending.bookingCode()).orElseThrow().getStatus());
    }

    @Test
    void tripGoesThroughCheckInDelayDepartureAndArrival() throws Exception {
        runner.start("S1", null, START);
        List<String> log = new ArrayList<>();
        TripStatus[] seen = new TripStatus[22];
        for (int hour = 0; hour < 22; hour++) {
            log.addAll(runner.step());
            seen[hour] = trip.getStatus();
        }

        // ως τις 17:00 προγραμματισμένο, στις 18:00 ανοίγει το check-in (3 ώρες πριν).
        assertEquals(TripStatus.SCHEDULED, seen[6]);                   // 17:00
        assertEquals(TripStatus.CHECK_IN_OPEN, seen[7]);               // 18:00
        // Το δελτίο των 18:30 μπαίνει στο βήμα των 19:00: καθυστέρηση ως τη λήξη, 22:00.
        assertEquals(TripStatus.DELAYED, seen[8]);                     // 19:00
        assertEquals(DEPARTURE.plusHours(1), trip.getDepartureDateTime());
        assertEquals(TripStatus.DELAYED, seen[10]);                    // 21:00: ακόμη καθυστερημένο
        assertEquals(TripStatus.DEPARTED, seen[11]);                   // 22:00: έκλεισε το check-in και έφυγε
        assertEquals(TripStatus.DEPARTED, seen[19]);                   // 06:00: ακόμη στη θάλασσα
        assertEquals(TripStatus.COMPLETED, seen[20]);                  // 07:00 της επομένης (22:00 + 9 ώρες)
        assertTrue(log.contains("Καιρός: T1 → DELAY"));
    }

    @Test
    void weatherServiceFailureDoesNotStopTheSimulationAndIsRetried() throws Exception {
        runner.start("S1", null, START);
        weatherFeed.failWith(new IntegrationException("mock server down", true));

        List<String> failed = runner.step();
        assertTrue(failed.get(0).startsWith("Αποτυχία υπηρεσίας καιρού"));

        weatherFeed.clearFailure();
        for (int hour = 0; hour < 9; hour++) {                         // ως τις 20:00 (το δελτίο εκδόθηκε 18:30)
            runner.step();
        }
        assertEquals(TripStatus.DELAYED, trip.getStatus());            // τα δελτία που χάθηκαν ξαναζητήθηκαν
    }

    @Test
    void noTripDepartsWhileTheWeatherIsUnknown() throws Exception {
        runner.start("S1", null, START);
        // Ως τις 20:00 καθυστερημένο· έπειτα ο καιρός δεν διαθέσιμος τη στιγμή της αναχώρησης (22:00).
        for (int hour = 0; hour < 10; hour++) {
            runner.step();
        }
        assertEquals(TripStatus.DELAYED, trip.getStatus());
        weatherFeed.failWith(new IntegrationException("mock server down", true));

        List<String> events = new ArrayList<>();
        events.addAll(runner.step());                                  // 21:00
        events.addAll(runner.step());                                  // 22:00: η ώρα αναχώρησης
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());
        assertTrue(events.stream().anyMatch(e -> e.contains("αναχώρηση σε αναμονή")));

        weatherFeed.clearFailure();
        runner.step();
        assertEquals(TripStatus.DEPARTED, trip.getStatus());
    }

    @Test
    void resetRestoresRealTimeEvenWhenTheScenarioServerFails() throws Exception {
        runner.start("S1", null, START);
        scenarios.failWith(new IntegrationException("mock server down", true));

        assertThrows(IntegrationException.class, () -> runner.reset());

        assertFalse(SystemClock.getInstance().isSimulated());
    }

    @Test
    void secondRunAppliesTheSameBulletinsAgain() throws Exception {
        runner.start("S1", null, START);
        for (int hour = 0; hour < 9; hour++) {
            runner.step();
        }
        assertEquals(TripStatus.DELAYED, trip.getStatus());
        runner.reset();

        trip.restoreSchedule(new SystemConfig(5, 3, 30));              // το δρομολόγιο ξαναγίνεται αρχικό
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        runner.start("S1", null, START);
        for (int hour = 0; hour < 9; hour++) {
            runner.step();
        }
        assertEquals(TripStatus.DELAYED, trip.getStatus());
    }

    @Test
    void resetReturnsToRealTime() throws Exception {
        runner.start("S1", null, START);
        runner.reset();

        assertFalse(SystemClock.getInstance().isSimulated());
        assertThrows(IllegalStateException.class, () -> runner.step());
    }

    @Test
    void nullStartTimeDoesNotSelectScenario() {
        assertThrows(NullPointerException.class, () -> runner.start("S1", null, null));
        assertFalse(SystemClock.getInstance().isSimulated());
        assertEquals(null, scenarios.selectedScenario());
        assertTrue(scenarios.selections().isEmpty());
    }
}
