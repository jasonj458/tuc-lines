package gr.tuc.tuclines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Files;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.service.FleetAdministrationService;
import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.simulation.SystemClock;

/** Η εφαρμογή στήνεται από τα .DAT του demo, χωρίς mock server, και δουλεύει από άκρη σε άκρη. */
class AppContextTest {

    private static final Path LEGACY = Path.of("data/demo/legacy");

    @TempDir
    Path storage;

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void firstStartImportsTheLegacyDataAndCreatesTheDemoSailings() {
        AppContext app = AppContext.create(storage, LEGACY, null);

        assertTrue(app.search.findTripCodes("CHQ", "PIR", LocalDate.of(2027, 7, 6)).contains("T101-20270706"));
        assertEquals(3, app.daos.getAgencyDAO().findAll().size());
        assertNull(app.simulation);                                     // χωρίς κλειδί δεν υπάρχει προσομοίωση
        assertTrue(Files.exists(storage.resolve("ports.json")));        // τα δεδομένα γράφτηκαν σε JSON
    }

    @Test
    void reopeningTheApplicationContinuesTheActiveSalesQueueWithoutSelectingTheScenarioAgain() throws Exception {
        var scenarios = new gr.tuc.tuclines.integration.fake.FakeScenarioService();
        var weather = new gr.tuc.tuclines.integration.fake.FakeWeatherService();
        var gateway = new gr.tuc.tuclines.integration.fake.FakeAgencyGateway();
        var mock = new gr.tuc.tuclines.integration.MockServices(scenarios, weather, gateway);
        var app = AppContext.create(storage, LEGACY, ignored -> mock);
        var day = LocalDate.of(2027, 7, 5);
        var start = day.atTime(8, 0);
        app.simulation.start("S1", day, start);
        var pending = app.bookings.createBooking(bookingRequest());
        app.bookings.confirmBooking(pending.bookingCode(), payment(pending));
        gateway.failWith(new gr.tuc.tuclines.interfaces.IntegrationException("Temporary failure", true));
        app.simulation.step();
        assertTrue(Files.exists(storage.resolve("sales-outbox.json")));
        SystemClock.getInstance().useRealTime();

        var reopened = AppContext.create(storage, LEGACY, ignored -> mock);
        assertEquals(start.plusHours(1), reopened.simulation.currentCheckpoint().time());
        gateway.clearFailure();
        reopened.simulation.start("S1", day, start.plusHours(1));
        reopened.simulation.step();
        reopened.simulation.step();

        assertEquals(List.of("S1"), scenarios.selections());
        assertEquals(List.of("SE0000001"), gateway.postedSalesEvents().stream()
                .map(gr.tuc.tuclines.interfaces.SalesEvent::eventId).toList());
        assertEquals(start.plusHours(1), gateway.postedSalesEvents().get(0).occurredAt());
    }

    @Test
    void aSecondStartReadsTheSavedDataWithoutDuplicates() {
        int trips = AppContext.create(storage, LEGACY, null).daos.getTripDAO().findAll().size();

        AppContext again = AppContext.create(storage, Path.of("does-not-exist"), null);   // δεν ξαναδιαβάζει .DAT

        assertEquals(trips, again.daos.getTripDAO().findAll().size());
    }

    @Test
    void aCustomerRegisteredThroughTheAppContextCanSignInAfterRestart() throws Exception {
        var app = AppContext.create(storage, LEGACY, null);
        app.accounts.register(new AccountService.RegistrationRequest("new-customer", "test123",
                "Test Customer", "customer@example.test", "6900000000", ChannelType.EMAIL,
                        LocalDate.of(1990, 1, 1)));

        var reopened = AppContext.create(storage, LEGACY, null);
        assertEquals(AccountService.Role.CUSTOMER, reopened.accounts.login("new-customer", "test123").role());
    }

    @Test
    void bookingsAndSeatAllocationsSurviveReloadAndCanStillBeSettled() throws Exception {
        var app = AppContext.create(storage, LEGACY, null);
        SystemClock.getInstance().setTime(LocalDate.of(2027, 7, 1).atTime(10, 0));
        var request = bookingRequest();
        int free = app.inventory.availability(request.tripCode()).seats(SeatCategory.DECK);
        var issued = app.bookings.createBooking(request);
        var confirmation = app.bookings.confirmBooking(issued.bookingCode(), payment(issued));
        var pending = app.bookings.createBooking(request);

        var reopened = AppContext.create(storage, LEGACY, null);
        reopened.setCurrentUser("P00001");
        assertEquals(2, reopened.bookingQueries.myBookings().size());
        assertEquals(free - 2, reopened.inventory.availability(request.tripCode()).seats(SeatCategory.DECK));
        var saved = reopened.daos.getBookingDAO().findById(issued.bookingCode()).orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, saved.getStatus());
        assertEquals(confirmation.ticketNumbers().get(0), saved.getTickets().get(0).getTicketNumber());
        assertEquals("TXN-1", saved.getPayments().get(0).getTransactionId());

        assertThrows(BookingException.class, () -> reopened.bookings.resumePending(pending.bookingCode(), "other"));
        var resumed = reopened.bookings.resumePending(pending.bookingCode(), "P00001");
        assertEquals(pending.quote().totalAmount(), resumed.quote().totalAmount());
        reopened.bookings.confirmBooking(resumed.bookingCode(), payment(resumed));
        var refund = reopened.bookings.cancelBooking(issued.bookingCode(), List.of());
        assertTrue(refund.refundAmount().signum() > 0);

        var finalApp = AppContext.create(storage, LEGACY, null);
        assertEquals(free - 1, finalApp.inventory.availability(request.tripCode()).seats(SeatCategory.DECK));
        assertEquals(BookingStatus.CANCELLED, finalApp.daos.getBookingDAO().findById(issued.bookingCode())
                .orElseThrow().getStatus());
        assertNotEquals(issued.bookingCode(), finalApp.bookings.createBooking(request).bookingCode());
    }

    @Test
    void fleetAndTariffsPersistWithoutChangingLockedPricesOrOversellingSeats() throws Exception {
        var app = AppContext.create(storage, LEGACY, null);
        SystemClock.getInstance().setTime(LocalDate.of(2027, 7, 1).atTime(10, 0));
        var pending = app.bookings.createBooking(bookingRequest());
        var admin = new FleetAdministrationService(app.daos, app.inventory, app::getCurrentUser);
        assertThrows(IllegalStateException.class, admin::overview);
        app.daos.getUserDAO().save("admin-test", new Admin("admin-test", "test123", "ADMIN"));
        app.setCurrentUser("admin-test");
        var ship = admin.overview().ships().stream().filter(vessel -> vessel.id().equals("KYD")).findFirst().orElseThrow();
        assertThrows(BookingException.class, () -> admin.saveShip(new FleetAdministrationService.ShipSpec(ship.id(),
                ship.name(), ship.readyMinutes(), Map.of(SeatCategory.NUMBERED_SEAT, 300), ship.vehicles())));
        assertThrows(IllegalStateException.class, () -> admin.deleteShip(ship.id()));
        assertThrows(IllegalStateException.class, () -> admin.saveShip(new FleetAdministrationService.ShipSpec("FIFTH",
                "Fifth", 15, Map.of(SeatCategory.DECK, 10), Map.of(VehicleCategory.CAR, 2))));
        admin.saveShip(new FleetAdministrationService.ShipSpec(ship.id(), "Κύδων Επίδειξης",
                ship.readyMinutes(), ship.seats(), ship.vehicles()));
        admin.assignShip(bookingRequest().tripCode(), "ITA");
        admin.saveTariff(new FleetAdministrationService.TariffSpec("T101", TariffCategoryType.SEAT,
                "DECK", Season.HIGH, new BigDecimal("55.50"), new BigDecimal("30")));
        assertEquals(pending.quote().totalAmount(), app.bookings.confirmBooking(pending.bookingCode(), payment(pending))
                .totalAmount());

        var reopened = AppContext.create(storage, LEGACY, null);
        assertEquals("Κύδων Επίδειξης", reopened.daos.getShipDAO().findById("KYD").orElseThrow().getName());
        assertEquals("ITA", reopened.daos.getTripDAO().findById(bookingRequest().tripCode()).orElseThrow()
                .getShip().getShipId());
        assertEquals(new BigDecimal("55.50"), reopened.bookings.createBooking(bookingRequest())
                .quote().passengers().get(0).fare());
    }

    private static BookingRequest bookingRequest() {
        return new BookingRequest("T101-20270706", "T101", LocalDate.of(2027, 7, 6), "P00001",
                List.of(new PassengerRequest("Test Customer", LocalDate.of(1990, 1, 1),
                        PassengerCategory.ADULT, SeatCategory.DECK, null, null, "AB123456")), List.of(), null);
    }

    private static PaymentRequest payment(PendingBooking pending) {
        return new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD);
    }

    @Test
    void portStaffCheckInRequiresTheRightPortAndMatchingDocuments() throws Exception {
        var app = AppContext.create(storage, LEGACY, null);
        var trip = app.daos.getTripDAO().findById("T101-20270706").orElseThrow();
        SystemClock.getInstance().setTime(trip.getDepartureDateTime().minusDays(1));
        app.setCurrentUser("P00001");
        var pending = app.bookings.createBooking(new BookingRequest(trip.getTripCode(),
                trip.getRoute().getRouteCode(), trip.getDepartureDateTime().toLocalDate(), "P00001",
                List.of(new PassengerRequest("Test Customer", LocalDate.of(1990, 1, 1),
                        PassengerCategory.STUDENT, SeatCategory.DECK, "ST-123", null, "AB123456")),
                List.of(), null));
        var result = app.bookings.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
        String ticket = result.ticketNumbers().get(0);
        SystemClock.getInstance().setTime(trip.getDepartureDateTime().minusHours(1));
        var ops = new PortOperationsService(app.daos, app::getCurrentUser, AppContext.CONFIG);
        assertThrows(IllegalStateException.class, () -> ops.checkIn(pending.bookingCode(), ticket, "AB123456", "ST-123"));
        app.daos.getUserDAO().save("staff", new PortStaff("staff", "staff123", "PS", trip.getRoute().getDeparturePort()));
        app.setCurrentUser("staff");
        assertThrows(IllegalArgumentException.class,
                () -> ops.checkIn(pending.bookingCode(), ticket, "AB123456", ""));
        ops.checkIn(pending.bookingCode(), ticket, "AB123456", "ST-123");
        assertTrue(app.daos.getBookingDAO().findById(pending.bookingCode()).orElseThrow()
                .getTickets().get(0).isCheckedIn());
        assertThrows(IllegalStateException.class,
                () -> ops.checkIn(pending.bookingCode(), ticket, "AB123456", "ST-123"));
    }

    @Test
    void aLoggedInCustomerCanBookAndSeeTheBooking() throws Exception {
        AppContext app = AppContext.create(storage, LEGACY, null);
        SystemClock.getInstance().setTime(LocalDate.of(2027, 7, 1).atTime(10, 0));

        app.setCurrentUser(app.accounts.login("P00001", "P00001").username());
        PendingBooking pending = app.bookings.createBooking(new BookingRequest("T101-20270706", "T101", LocalDate.of(2027, 7, 6), "P00001",
                List.of(new PassengerRequest("Πελάτης Ένα", LocalDate.of(1990, 1, 1), PassengerCategory.ADULT,
                        SeatCategory.DECK, null, null)), List.of(), null));

        app.bookings.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));        // πληρωμή σε χρόνο demo

        assertEquals(1, app.bookingQueries.myBookings().size());
        assertEquals(BookingStatus.CONFIRMED, app.bookingQueries.myBookings().get(0).getStatus());

        // Ακύρωση δρομολογίου: ο πελάτης (κανάλι email) ειδοποιείται χωρίς αποτυχία.
        app.daos.getTripDAO().findById("T101-20270706").orElseThrow().cancel("Απαγορευτικό");
        List<Notification> sent = app.daos.getNotificationDAO().findAll();
        assertFalse(sent.isEmpty());
        assertTrue(sent.stream().allMatch(n -> n.getStatus() == NotificationStatus.SENT));
    }

    @Test
    void dotEnvLoaderReadsValuesAndIgnoresComments() throws Exception {
        Path dotEnv = storage.resolve(".env");
        java.nio.file.Files.writeString(dotEnv, """
                # comment
                TUC_WEATHER_PROVIDER="HNMS"
                TUC_ADMIN_PASSWORD='secret'
                """);
        var env = AppContext.mergedEnvironment(dotEnv);
        assertEquals("HNMS", env.get("TUC_WEATHER_PROVIDER"));
        assertEquals("secret", env.get("TUC_ADMIN_PASSWORD"));
    }

    @Test
    void notificationsAndAgencyRequestsPersistAcrossRestartAndPreventDuplicateSettlement() throws Exception {
        var app = AppContext.create(storage, LEGACY, null);
        var customer = (gr.tuc.tuclines.model.users.Customer) app.daos.getUserDAO().findById("P00001").orElseThrow();
        var nSent = new Notification("N-SENT", ChannelType.EMAIL, "Εστάλη", NotificationStatus.SENT);
        nSent.setCustomer(customer);
        var nFailed = new Notification("N-FAIL", ChannelType.EMAIL, "Απέτυχε", NotificationStatus.FAILED);
        nFailed.setCustomer(customer);
        app.daos.getNotificationDAO().save("N-SENT", nSent);
        app.daos.getNotificationDAO().save("N-FAIL", nFailed);

        var agency = app.daos.getAgencyDAO().findAll().get(0);
        var settlement1 = new gr.tuc.tuclines.model.users.AgencyRequest("REQ-S1",
                gr.tuc.tuclines.model.users.AgencyRequestType.SETTLEMENT, java.math.BigDecimal.ONE,
                java.time.LocalDateTime.of(2027, 7, 1, 10, 0),
                gr.tuc.tuclines.model.users.AgencyRequestStatus.RECEIVED);
        settlement1.setDetails(new gr.tuc.tuclines.model.users.AgencyRequestDetails(
                null, null, null, null, 0, null, null, null, null,
                new java.math.BigDecimal("100.00"), "PAY-REF-1", null));
        agency.addRequest(settlement1);
        var res1 = app.agencyRequests.process(List.of(settlement1));
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.ACCEPTED, res1.get(0).status());

        var reopened = AppContext.create(storage, LEGACY, null);
        assertEquals(NotificationStatus.SENT,
                reopened.daos.getNotificationDAO().findById("N-SENT").orElseThrow().getStatus());
        assertEquals(NotificationStatus.SENT,
                reopened.daos.getNotificationDAO().findById("N-FAIL").orElseThrow().getStatus());

        assertTrue(reopened.agencyRequests.process(List.of(settlement1)).isEmpty());

        var settlementDupRef = new gr.tuc.tuclines.model.users.AgencyRequest("REQ-S2",
                gr.tuc.tuclines.model.users.AgencyRequestType.SETTLEMENT, java.math.BigDecimal.ONE,
                java.time.LocalDateTime.of(2027, 7, 1, 11, 0),
                gr.tuc.tuclines.model.users.AgencyRequestStatus.RECEIVED);
        settlementDupRef.setDetails(new gr.tuc.tuclines.model.users.AgencyRequestDetails(
                null, null, null, null, 0, null, null, null, null,
                new java.math.BigDecimal("100.00"), "PAY-REF-1", null));
        reopened.daos.getAgencyDAO().findById(agency.getAgencyCode()).orElseThrow().addRequest(settlementDupRef);
        var res2 = reopened.agencyRequests.process(List.of(settlementDupRef));
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.REJECTED, res2.get(0).status());
    }
}
