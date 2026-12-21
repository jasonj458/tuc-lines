package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.importer.LegacyImporter;
import gr.tuc.tuclines.integration.fake.FakeAgencyGateway;
import gr.tuc.tuclines.integration.fake.FakeScenarioService;
import gr.tuc.tuclines.integration.fake.FakeWeatherService;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;

class OperationsFindingsTest {

    private static final LocalDateTime START = LocalDateTime.of(2027, 7, 5, 10, 0);
    private static final LocalDateTime DEPARTURE = ServiceFixtures.DEPARTURE;

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void fallbackSeedAndLegacyImportMatchBr004ReadyTimes() {
        JsonDAOFactory seed = new JsonDAOFactory(Path.of("data/demo/seed"));
        assertEquals(Duration.ofHours(2), seed.getShipDAO().findById("KYD").orElseThrow().getGettingReadyTime());
        assertEquals(Duration.ofHours(2), seed.getShipDAO().findById("ELY").orElseThrow().getGettingReadyTime());
        assertEquals(Duration.ofHours(2), seed.getShipDAO().findById("ITA").orElseThrow().getGettingReadyTime());
        assertEquals(Duration.ofHours(1), seed.getShipDAO().findById("ARA").orElseThrow().getGettingReadyTime());

        InMemoryDAOFactory imported = new InMemoryDAOFactory();
        new LegacyImporter(imported).importFolder(Path.of("data/demo/legacy"));
        assertEquals(Duration.ofHours(2), imported.getShipDAO().findById("KYD").orElseThrow().getGettingReadyTime());
        assertEquals(Duration.ofHours(1), imported.getShipDAO().findById("ARA").orElseThrow().getGettingReadyTime());
    }

    @Test
    void hourlyStepExpiresThenAppliesWeatherThenAgenciesThenTripTransitions() throws Exception {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));
        SystemConfig config = new SystemConfig(5, 3, 30);
        BookingLifecycleService lifecycle = lifecycle(daos, config);
        WeatherDisruptionService weather = weather(daos, lifecycle, config, false);
        WeatherBulletin warn = new WeatherBulletin("W-WARN", "CHQ", LocalDateTime.of(2027, 7, 5, 20, 15),
                WeatherBulletinKind.WIND_FORECAST, DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), 8, null);
        FakeWeatherService feed = new FakeWeatherService(List.of(warn), WeatherBulletin::getIssuedAt);

        Agency agency = agency(daos);
        AgencyRequest reserve = request("R-ORDER", agency, LocalDateTime.of(2027, 7, 5, 20, 20));
        FakeAgencyGateway gateway = new FakeAgencyGateway(List.of(reserve), AgencyRequest::getReceivedAt, r -> "AEGH");
        AgencyRequestService agencies = agencies(daos, config);
        SimulationRunner runner = new SimulationRunner(new FakeScenarioService(), feed, weather, lifecycle,
                daos.getTripDAO(), config, gateway, agencies);
        runner.start("S1", null, LocalDateTime.of(2027, 7, 5, 20, 0));

        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", START.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult("Νίκος", SeatCategory.DECK)), List.of(), null));
        List<String> events = runner.step();

        int expireIdx = indexOf(events, "Έληξε η κράτηση " + pending.bookingCode());
        int weatherIdx = indexOf(events, "Καιρός:");
        int agencyIdx = indexOf(events, "Αίτημα πρακτορείου");
        int tripIdx = indexOf(events, "Δρομολόγιο T1");
        assertTrue(expireIdx >= 0 && weatherIdx >= 0 && expireIdx < weatherIdx, events.toString());
        assertTrue(weatherIdx < agencyIdx, events.toString());
        assertTrue(agencyIdx < tripIdx, events.toString());
        assertEquals(TripStatus.DEPARTED, trip.getStatus());
    }

    @Test
    void resetRestoresCancelledAndDepartedTripsForReplay() throws Exception {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        SystemConfig config = new SystemConfig(5, 3, 30);
        BookingLifecycleService lifecycle = lifecycle(daos, config);
        WeatherDisruptionService weather = weather(daos, lifecycle, config, false);
        WeatherBulletin cancelBan = new WeatherBulletin("WX-CANCEL", "CHQ", START.plusHours(8),
                WeatherBulletinKind.SAILING_BAN, DEPARTURE.minusHours(1), DEPARTURE.plusHours(4), null, null);
        SimulationRunner runner = new SimulationRunner(new FakeScenarioService(),
                new FakeWeatherService(List.of(cancelBan), WeatherBulletin::getIssuedAt),
                weather, lifecycle, daos.getTripDAO(), config);
        runner.start("S1", LocalDate.of(2027, 7, 5), START);
        for (int i = 0; i < 9; i++) {
            runner.step();
        }
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        runner.reset();
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());

        runner.start("S1", DEPARTURE.toLocalDate(), DEPARTURE);
        trip.setStatus(TripStatus.CHECK_IN_CLOSED);
        trip.depart();
        runner.reset();
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
        assertEquals(null, trip.getActualDepartureTime());
    }

    @Test
    void permanentAgencyResultErrorsStayVisibleAndAreNotResubmitted() throws Exception {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        SystemConfig config = new SystemConfig(5, 3, 30);
        BookingLifecycleService lifecycle = lifecycle(daos, config);
        WeatherDisruptionService weather = weather(daos, lifecycle, config, false);
        Agency agency = agency(daos);
        AgencyRequest reserve = request("REQ-1", agency, START.plusMinutes(30));
        AtomicInteger posts = new AtomicInteger();
        AgencyGateway gateway = new AgencyGateway() {
            @Override
            public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive) {
                return List.of(reserve).stream()
                        .filter(r -> r.getReceivedAt().isAfter(fromExclusive) && !r.getReceivedAt().isAfter(toInclusive))
                        .toList();
            }

            @Override
            public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive,
                    String agencyCode) {
                return fetchRequests(fromExclusive, toInclusive);
            }

            @Override
            public ResultsReport postResults(List<AgencyRequestResult> results) {
                posts.incrementAndGet();
                return new ResultsReport(0, List.of(), List.of("REQ-1 invalid result"));
            }

            @Override
            public SalesEventsReport postSalesEvents(List<SalesEvent> events) {
                return new SalesEventsReport(events.size(), List.of(), List.of());
            }
        };
        SimulationRunner runner = new SimulationRunner(new FakeScenarioService(),
                new FakeWeatherService(List.of(), WeatherBulletin::getIssuedAt),
                weather, lifecycle, daos.getTripDAO(), config, gateway, agencies(daos, config));
        runner.start("S1", null, START);

        List<String> first = runner.step();
        assertTrue(first.stream().anyMatch(e -> e.contains("REQ-1 invalid result")), first.toString());
        assertTrue(first.stream().anyMatch(e -> e.contains("χωρίς αυτόματη επανυποβολή")), first.toString());
        assertEquals(1, posts.get());
        assertTrue(runner.currentCheckpoint().pendingResults().isEmpty());

        List<String> second = runner.step();
        assertEquals(1, posts.get());
        assertFalse(second.stream().anyMatch(e -> e.contains("REQ-1 invalid result")));
    }

    @Test
    void approvalDepartRequiresClosedCheckInAndNoBanAndOverridesUnknownWeather() {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getPortDAO().save("CHQ", trip.getRoute().getDeparturePort());
        daos.getUserDAO().save("staff", new PortStaff("staff", "pw", "PS1", trip.getRoute().getDeparturePort()));
        SystemConfig config = new SystemConfig(5, 3, 30);
        SystemClock.getInstance().setTime(DEPARTURE.minusHours(1));
        trip.refreshCheckIn(config);
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());

        daos.getUserDAO().save("admin", new gr.tuc.tuclines.model.users.Admin("admin", "pw", "A1"));
        PortOperationsService openCheckIn = new PortOperationsService(daos, () -> "admin", config, () -> false);
        assertThrows(IllegalStateException.class, () -> openCheckIn.approveDeparture("T1"));

        SystemClock.getInstance().setTime(DEPARTURE);
        trip.refreshCheckIn(config);
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());

        PortOperationsService banned = new PortOperationsService(daos, () -> "admin", config,
                () -> false, ignored -> true, (booking, tickets) -> { });
        IllegalStateException ban = assertThrows(IllegalStateException.class, () -> banned.approveDeparture("T1"));
        assertTrue(ban.getMessage().contains("απαγορευτικό"));
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());

        PortOperationsService unknownWeather = new PortOperationsService(daos, () -> "staff", config, () -> false);
        assertThrows(IllegalStateException.class, () -> unknownWeather.depart("T1"));
        assertThrows(IllegalStateException.class, () -> unknownWeather.approveDeparture("T1"));
        openCheckIn.approveDeparture("T1");
        assertEquals(TripStatus.DEPARTED, trip.getStatus());
    }

    @Test
    void adminWeatherCancelDelayHoursChangeAutomaticCancellation(@TempDir Path dir) {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory daos = persistNetwork(dir);
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        SystemConfig config = new SystemConfig(5, 3, 30);
        FleetAdministrationService fleet = new FleetAdministrationService(daos,
                new TripInventoryService(daos.getTripDAO(), config), () -> "admin", config, daos::saveSystemConfig);
        fleet.updateSystemConfig(new FleetAdministrationService.ConfigSpec(5, 3, 30, 30, 60, 90, 4));
        assertEquals(4, config.getWeatherCancelDelayHours());
        assertEquals(4, new JsonDAOFactory(dir).systemConfig().orElseThrow().getWeatherCancelDelayHours());

        BookingLifecycleService lifecycle = lifecycle(daos, config);
        WeatherDisruptionService weather = new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(Set.of(), config),
                new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of()),
                lifecycle, config);
        WeatherBulletin longBan = new WeatherBulletin("WX-4H", "CHQ", ServiceFixtures.NOW,
                WeatherBulletinKind.SAILING_BAN, DEPARTURE.minusHours(1), DEPARTURE.plusHours(3).plusMinutes(30),
                null, null);
        weather.applyBulletin(longBan);
        Trip delayed = daos.getTripDAO().findById("T1").orElseThrow();
        assertEquals(TripStatus.DELAYED, delayed.getStatus());
        assertEquals(DEPARTURE.plusHours(3).plusMinutes(30), delayed.getDepartureDateTime());

        config.setWeatherCancelDelayHours(3);
        delayed.restoreSchedule(config);
        weather.reset();
        weather.applyBulletin(new WeatherBulletin("WX-3H", "CHQ", ServiceFixtures.NOW.plusMinutes(1),
                WeatherBulletinKind.SAILING_BAN, DEPARTURE.minusHours(1), DEPARTURE.plusHours(3).plusMinutes(30),
                null, null));
        assertEquals(TripStatus.CANCELLED, daos.getTripDAO().findById("T1").orElseThrow().getStatus());
    }

    @Test
    void sameVesselCannotDepartOnOverlappingOppositeTrips() throws Exception {
        InMemoryDAOFactory daos = new InMemoryDAOFactory();
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", ServiceFixtures.PORT_FEE);
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", ServiceFixtures.PORT_FEE);
        Port mlo = new Port("MLO", "Μήλος", "Κυκλάδες", ServiceFixtures.PORT_FEE);
        Ship kydon = new Ship("KYD", "Κύδων", Duration.ofHours(2));
        Route ab = new Route("R-AB", LocalTime.of(21, 0), Duration.ofHours(9), "1111111",
                LocalDate.of(2027, 6, 1), LocalDate.of(2027, 9, 30), Boolean.TRUE, chq, pir, kydon);
        Route ba = new Route("R-BA", LocalTime.of(21, 0), Duration.ofHours(9), "1111111",
                LocalDate.of(2027, 6, 1), LocalDate.of(2027, 9, 30), Boolean.TRUE, pir, chq, kydon);
        Trip t101 = ab.scheduleTrip("T101", DEPARTURE, DEPARTURE.plusHours(9), kydon);
        Trip t102 = ba.scheduleTrip("T102", DEPARTURE, DEPARTURE.plusHours(9), kydon);
        daos.getTripDAO().save("T101", t101);
        daos.getTripDAO().save("T102", t102);

        SystemConfig config = new SystemConfig(5, 3, 30);
        SimulationRunner runner = new SimulationRunner(new FakeScenarioService(),
                new FakeWeatherService(List.of(), WeatherBulletin::getIssuedAt),
                weather(daos, lifecycle(daos, config), config, false),
                lifecycle(daos, config), daos.getTripDAO(), config);
        runner.start("S1", null, LocalDateTime.of(2027, 7, 5, 20, 0));
        List<String> events = runner.step();

        assertEquals(TripStatus.DEPARTED, t101.getStatus());
        assertEquals(TripStatus.CHECK_IN_CLOSED, t102.getStatus());
        assertTrue(events.stream().anyMatch(e -> e.contains("πλοίο εκτελεί άλλο δρομολόγιο")), events.toString());
        assertTrue(TripReadiness.shipIsSailing(t102, List.of(t101, t102)));
        assertFalse(TripReadiness.isReady(t102, List.of(t101, t102), DEPARTURE));
        daos.getUserDAO().save("admin", new gr.tuc.tuclines.model.users.Admin("admin", "pw", "A1"));
        var port = new PortOperationsService(daos, () -> "admin", config, () -> false);
        assertThrows(IllegalStateException.class, () -> port.approveDeparture("T102"));
        assertEquals(TripStatus.CHECK_IN_CLOSED, t102.getStatus());

        // Ίδια κατεύθυνση και ίδια ώρα αναχώρησης στο ίδιο πλοίο εξακολουθεί να μπλοκάρει
        Trip dup = ab.scheduleTrip("T101-DUP", DEPARTURE, DEPARTURE.plusHours(9), kydon);
        assertTrue(TripReadiness.shipIsSailing(dup, List.of(t101, dup)));

        // Διαδοχικά σκέλη στο ίδιο πλοίο (T401 07:30->11:30, T402 14:00->18:00) συνεχίζουν να ελέγχονται
        Ship ita = new Ship("ITA", "Ιθάκη", Duration.ofHours(2));
        Route out = new Route("R-OUT", LocalTime.of(7, 30), Duration.ofHours(4), "0101010",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, pir, mlo, ita);
        Route ret = new Route("R-RET", LocalTime.of(14, 0), Duration.ofHours(4), "0101010",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, mlo, pir, ita);
        LocalDateTime t401Dep = LocalDateTime.of(2027, 7, 6, 7, 30);
        LocalDateTime t402Dep = LocalDateTime.of(2027, 7, 6, 14, 0);
        Trip t401 = out.scheduleTrip("T401", t401Dep, t401Dep.plusHours(4), ita);
        Trip t402 = ret.scheduleTrip("T402", t402Dep, t402Dep.plusHours(4), ita);
        t401.setStatus(TripStatus.CHECK_IN_CLOSED);
        t401.depart();
        assertTrue(TripReadiness.shipIsSailing(t402, List.of(t401, t402)));
        assertFalse(TripReadiness.isReady(t402, List.of(t401, t402), t402Dep));

        t401.arrive();
        t401.setActualArrivalTime(LocalDateTime.of(2027, 7, 6, 13, 0));
        assertFalse(TripReadiness.shipIsSailing(t402, List.of(t401, t402)));
        assertFalse(TripReadiness.isReady(t402, List.of(t401, t402), t402Dep));
        assertTrue(TripReadiness.isReady(t402, List.of(t401, t402), LocalDateTime.of(2027, 7, 6, 15, 0)));
    }

    private static BookingLifecycleService lifecycle(InMemoryDAOFactory daos, SystemConfig config) {
        return new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO(), config),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(),
                new StandardRefundPolicy(config), config);
    }

    private static BookingLifecycleService lifecycle(JsonDAOFactory daos, SystemConfig config) {
        return new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO(), config),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(),
                new StandardRefundPolicy(config), config);
    }

    private static WeatherDisruptionService weather(InMemoryDAOFactory daos, BookingLifecycleService lifecycle,
            SystemConfig config, boolean smallShip) {
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.IN_APP, new SimulatedChannel()));
        return new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(smallShip ? Set.of("S1") : Set.of(), config),
                notifier, lifecycle, config);
    }

    private static AgencyRequestService agencies(InMemoryDAOFactory daos, SystemConfig config) {
        return new AgencyRequestService(daos, new TripInventoryService(daos.getTripDAO(), config),
                new TariffPricingService(daos.getTripDAO()), new StandardRefundPolicy(config),
                new ArrivalOrderPolicy());
    }

    private static Agency agency(InMemoryDAOFactory daos) {
        Agency agency = new Agency("AEGH", "Αιγαίο", null, "AEGH", new BigDecimal("8.00"), true,
                new AgencyWallet(null, new BigDecimal("1000.00")));
        daos.getAgencyDAO().save("AEGH", agency);
        return agency;
    }

    private static AgencyRequest request(String id, Agency agency, LocalDateTime receivedAt) {
        AgencyRequest reserve = new AgencyRequest(id, AgencyRequestType.BOOK, null, receivedAt,
                AgencyRequestStatus.RECEIVED);
        agency.addRequest(reserve);
        reserve.setDetails(new AgencyRequestDetails("AEGH-" + id, "T1",
                List.of(new AgencyRequestDetails.Accommodation(SeatCategory.DECK, 1, 1)),
                null, 0, null, null, null, null, null, null, null));
        return reserve;
    }

    private static JsonDAOFactory persistNetwork(Path dir) {
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        var route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", DEPARTURE, DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        return daos;
    }

    private static int indexOf(List<String> events, String token) {
        for (int i = 0; i < events.size(); i++) {
            if (events.get(i).contains(token)) {
                return i;
            }
        }
        return -1;
    }
}
