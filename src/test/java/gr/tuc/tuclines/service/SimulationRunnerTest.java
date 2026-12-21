package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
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
import gr.tuc.tuclines.integration.fake.FakeAgencyGateway;
import gr.tuc.tuclines.integration.fake.FakeScenarioService;
import gr.tuc.tuclines.integration.fake.FakeWeatherService;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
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
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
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
    private WeatherDisruptionService weather;
    private SystemConfig config;

    @BeforeEach
    void setUp() throws Exception {
        daos = ServiceFixtures.daos();
        trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));

        config = new SystemConfig(5, 3, 30);
        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(), new StandardRefundPolicy());
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.IN_APP, new SimulatedChannel()));
        notifier.watch(daos.getTripDAO());
        weather = new WeatherDisruptionService(daos.getTripDAO(),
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
    void agencyRequestsAreFetchedAgainAfterAFailureProcessedAndAnswered() throws Exception {
        Agency agency = new Agency("AEGH", "Αιγαίο", null, "AEGH", new BigDecimal("8.00"), true,
                new AgencyWallet(null, new BigDecimal("1000.00")));
        daos.getAgencyDAO().save("AEGH", agency);
        AgencyRequest reserve = new AgencyRequest("R1", AgencyRequestType.BOOK, null, START.plusMinutes(30),
                AgencyRequestStatus.RECEIVED);
        agency.addRequest(reserve);
        reserve.setDetails(new AgencyRequestDetails("AEGH-0001", "T1",
                List.of(new AgencyRequestDetails.Accommodation(SeatCategory.DECK, 2, 1)),
                null, 0, null, null, null, null, null, null, null));
        FakeAgencyGateway gateway = new FakeAgencyGateway(List.of(reserve), AgencyRequest::getReceivedAt, r -> "AEGH");
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO());
        AgencyRequestService agencies = new AgencyRequestService(daos, inventory,
                new TariffPricingService(daos.getTripDAO()), new StandardRefundPolicy(), new ArrivalOrderPolicy());
        SimulationRunner withAgencies = new SimulationRunner(scenarios, weatherFeed, weather, lifecycle,
                daos.getTripDAO(), config, gateway, agencies);
        withAgencies.start("S1", null, START);

        gateway.failWith(new IntegrationException("mock server down", true));
        assertTrue(withAgencies.step().contains("Αποτυχία λήψης αιτημάτων πρακτορείων: mock server down"));
        gateway.clearFailure();
        List<String> events = withAgencies.step();                     // ξαναζητά από τις 10:00

        assertTrue(events.contains("Αίτημα πρακτορείου R1: ACCEPTED"));
        List<AgencyRequestResult> posted = gateway.postedResults();
        assertEquals(1, posted.size());
        assertEquals("AG0001", posted.get(0).bookingCode());
        assertEquals(1, inventory.availability("T1").seats(SeatCategory.DECK));
    }

    @Test
    void customerSalesAreDeclaredAtTheEndOfTheStep() throws Exception {
        gr.tuc.tuclines.integration.fake.FakeSalesEventSender sender =
                new gr.tuc.tuclines.integration.fake.FakeSalesEventSender();
        SalesEventReporter reporter = new SalesEventReporter(daos.getBookingDAO(), sender,
                gr.tuc.tuclines.interfaces.SalesEvent.Channel.WEB);
        runner.setSalesReporter(reporter);
        runner.start("S1", null, START);
        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", START.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult("Νίκος", SeatCategory.DECK)), List.of(), null));
        lifecycle.confirmBooking(pending.bookingCode(), new gr.tuc.tuclines.interfaces.PaymentRequest(
                pending.bookingCode(), pending.quote().totalAmount(),
                gr.tuc.tuclines.model.users.PaymentMethodType.CARD));

        List<String> events = runner.step();

        assertTrue(events.contains("Δηλώθηκαν 1 γεγονότα πωλήσεων"));
        assertEquals(List.of("SOLD"), sender.postedSalesEvents().stream()
                .map(gr.tuc.tuclines.interfaces.SalesEvent::type).toList());

        // Ο server δεν απαντά: η δήλωση μένει σε αναμονή. Μετά το reset δεν μένει τίποτα από την εκτέλεση.
        sender.failWith(new IntegrationException("mock server down", true));
        PendingBooking second = lifecycle.createBooking(new BookingRequest("T1", "R1", START.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult("Νίκος", SeatCategory.DECK)), List.of(), null));
        lifecycle.confirmBooking(second.bookingCode(), new gr.tuc.tuclines.interfaces.PaymentRequest(
                second.bookingCode(), second.quote().totalAmount(), gr.tuc.tuclines.model.users.PaymentMethodType.CARD));
        runner.step();
        assertEquals(1, reporter.pending());
        runner.reset();
        assertEquals(0, reporter.pending());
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

    @Test
    void checkpointPreservesPendingAgencyResults() {
        var result = gr.tuc.tuclines.interfaces.AgencyRequestResult.rejected("REQ-1", "Αποτυχία", START);
        var saved = new SimulationRunner.Checkpoint("S1", START.toLocalDate(), START.plusHours(1),
                START, START, java.util.List.of(result));
        runner.configureCheckpoint(saved, ignored -> { });
        var restored = runner.currentCheckpoint();
        assertEquals(1, restored.pendingResults().size());
        assertEquals("REQ-1", restored.pendingResults().get(0).requestId());
    }
}
