package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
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
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.policy.WeatherDecision;
import gr.tuc.tuclines.policy.WeatherDecision.Action;
import gr.tuc.tuclines.simulation.SystemClock;

/** L9: πολιτική καιρού (BR-050 έως BR-054) πάνω στο δρομολόγιο T1 (Σούδα → Πειραιάς, 21:00). */
class WeatherDisruptionServiceTest {

    private static final LocalDateTime DEPARTURE = ServiceFixtures.DEPARTURE;

    private InMemoryDAOFactory daos;
    private Trip trip;
    private ScriptedPaymentService payments;
    private BookingLifecycleService lifecycle;
    private SimulatedChannel inApp;
    private int nextBulletin = 1;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));
        payments = new ScriptedPaymentService();
        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), payments, new StandardRefundPolicy());
        inApp = new SimulatedChannel();
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    /** Η υπηρεσία με το πλοίο S1 ως συμβατικό ή ως μικρό πλοίο (Αράδαινα). */
    private WeatherDisruptionService service(boolean smallShip) {
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.IN_APP, inApp));
        notifier.watch(daos.getTripDAO());
        StandardWeatherPolicy policy = new StandardWeatherPolicy(smallShip ? Set.of("S1") : Set.of());
        return new WeatherDisruptionService(daos.getTripDAO(), policy, notifier, lifecycle,
                new SystemConfig(5, 3, 30));
    }

    private WeatherBulletin ban(String port, LocalDateTime from, LocalDateTime to, String supersedes) {
        return new WeatherBulletin("B" + nextBulletin++, port, ServiceFixtures.NOW, WeatherBulletinKind.SAILING_BAN,
                from, to, null, supersedes);
    }

    private WeatherBulletin wind(int beaufort) {
        return wind("CHQ", DEPARTURE, beaufort);
    }

    private WeatherBulletin wind(String port, LocalDateTime around, int beaufort) {
        return new WeatherBulletin("B" + nextBulletin++, port, ServiceFixtures.NOW,
                WeatherBulletinKind.WIND_FORECAST, around.minusHours(2), around.plusHours(2), beaufort, null);
    }

    private PendingBooking confirmedBooking() throws Exception {
        return confirmedBooking("Νίκος");
    }

    private PendingBooking confirmedBooking(String passenger) throws Exception {
        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", DEPARTURE.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult(passenger, SeatCategory.DECK)), List.of(), null));
        lifecycle.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
        return pending;
    }

    @Test
    void banUpToThreeHoursDelaysTheTripToTheBanEnd() throws Exception {
        confirmedBooking();
        WeatherBulletin ban = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null);

        Map<String, Action> result = service(false).applyBulletin(ban);

        assertEquals(Map.of("T1", Action.DELAY), result);
        assertEquals(TripStatus.DELAYED, trip.getStatus());
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
        assertEquals(List.of(trip), ban.getAffectedTrips());
        assertEquals(1, inApp.sent().size());               // ο Observer ειδοποίησε για την καθυστέρηση
    }

    @Test
    void banLongerThanThreeHoursCancelsAndRefundsEveryone() throws Exception {
        PendingBooking first = confirmedBooking("Νίκος");
        PendingBooking second = confirmedBooking("Ελένη");
        WeatherDisruptionService weather = service(false);

        Map<String, Action> result = weather.applyBulletin(
                ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(4), null));

        assertEquals(Map.of("T1", Action.CANCEL), result);
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        assertEquals(2, payments.refunds);
        assertEquals(first.quote().totalAmount(), payments.lastRefund);       // BR-020: πλήρης
        for (PendingBooking booking : List.of(first, second)) {
            assertEquals(BookingStatus.CANCELLED,
                    daos.getBookingDAO().findById(booking.bookingCode()).orElseThrow().getStatus());
        }
        assertEquals(2, inApp.sent().size());
        assertTrue(weather.getFailedRefunds().isEmpty());
    }

    @Test
    void failedRefundIsKeptForRetry() throws Exception {
        PendingBooking booking = confirmedBooking();
        payments.rejectNextRefund = true;
        WeatherDisruptionService weather = service(false);

        weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(4), null));

        assertEquals(List.of(booking.bookingCode()), weather.getFailedRefunds());
        assertEquals(List.of(), lifecycle.refundCancelledTrip(trip));        // η νέα προσπάθεια πετυχαίνει
    }

    @Test
    void longerRevisionMovesTheDelayedTripAgainAndNotifies() throws Exception {
        confirmedBooking();
        WeatherDisruptionService weather = service(false);
        WeatherBulletin first = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null);
        weather.applyBulletin(first);

        weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(3), first.getBulletinId()));

        assertEquals(TripStatus.DELAYED, trip.getStatus());
        assertEquals(DEPARTURE.plusHours(3), trip.getDepartureDateTime());   // 3 ώρες από την αρχική ώρα
        assertEquals(2, inApp.sent().size());               // καθυστέρηση + νέα ώρα
        assertTrue(inApp.sent().get(1).getMessage().contains("06/07 00:00"));
    }

    @Test
    void shorterRevisionMovesTheDepartureEarlier() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin first = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(3), null);
        weather.applyBulletin(first);

        weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), first.getBulletinId()));

        assertEquals(DEPARTURE.plusHours(1), trip.getDepartureDateTime());   // πρώτη επιτρεπτή ώρα (G306)
    }

    @Test
    void secondBanOverTheDelayedDepartureDelaysAgain() {
        WeatherDisruptionService weather = service(false);
        weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null));

        // Νέο δελτίο (όχι αναθεώρηση) που δεν καλύπτει την αρχική ώρα, αλλά καλύπτει τη νέα.
        weather.applyBulletin(ban("CHQ", DEPARTURE.plusMinutes(30), DEPARTURE.plusHours(2), null));

        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
    }

    @Test
    void staleOrUnrelatedBulletinsDoNotChangeTheSchedule() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin first = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null);
        weather.applyBulletin(first);
        WeatherBulletin revision = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), first.getBulletinId());
        weather.applyBulletin(revision);

        // Αναθεώρηση άλλου δελτίου που δεν αφορούσε το T1: δεν το επαναφέρει.
        assertTrue(weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(5), DEPARTURE.minusHours(4), "X9"))
                .isEmpty());
        // Ένα παλιό δελτίο, ήδη αναθεωρημένο, δεν εφαρμόζεται ξανά.
        WeatherBulletin old = new WeatherBulletin(first.getBulletinId(), "CHQ", ServiceFixtures.NOW,
                WeatherBulletinKind.SAILING_BAN, DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null, null);
        assertTrue(weather.applyBulletin(old).isEmpty());

        assertEquals(TripStatus.DELAYED, trip.getStatus());
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
    }

    @Test
    void liftingOneOverlappingBanKeepsTheOtherInForce() throws Exception {
        confirmedBooking();
        WeatherDisruptionService weather = service(false);
        WeatherBulletin first = ban("CHQ", DEPARTURE.minusMinutes(30), DEPARTURE.plusHours(1), null);
        WeatherBulletin second = ban("CHQ", DEPARTURE.minusMinutes(10), DEPARTURE.plusHours(2), null);
        weather.applyBulletin(first);
        weather.applyBulletin(second);
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
        int notices = inApp.sent().size();

        assertTrue(weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(3),
                DEPARTURE.minusHours(2), first.getBulletinId())).isEmpty());
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
        assertEquals(TripStatus.DELAYED, trip.getStatus());
        assertEquals(notices, inApp.sent().size());

        assertEquals(Map.of("T1", Action.RESTORE), weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(3),
                DEPARTURE.minusHours(2), second.getBulletinId())));
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
    }

    @Test
    void adjacentBanAlreadyKnownExtendsTheDelay() {
        WeatherDisruptionService weather = service(false);
        assertTrue(weather.applyBulletin(ban("CHQ", DEPARTURE.plusHours(1), DEPARTURE.plusHours(3), null)).isEmpty());

        assertEquals(Map.of("T1", Action.DELAY), weather.applyBulletin(
                ban("CHQ", DEPARTURE.minusMinutes(30), DEPARTURE.plusHours(1), null)));

        assertEquals(DEPARTURE.plusHours(3), trip.getDepartureDateTime());
        assertEquals(TripStatus.DELAYED, trip.getStatus());
    }

    @Test
    void gapBetweenBansAllowsDepartureAtTheEndOfTheFirst() {
        WeatherDisruptionService weather = service(false);
        weather.applyBulletin(ban("CHQ", DEPARTURE.plusHours(2), DEPARTURE.plusHours(5), null));

        weather.applyBulletin(ban("CHQ", DEPARTURE.minusMinutes(30), DEPARTURE.plusHours(1), null));

        assertEquals(DEPARTURE.plusHours(1), trip.getDepartureDateTime());
        assertEquals(TripStatus.DELAYED, trip.getStatus());
    }

    @Test
    void combinedBansCancelWhenDepartureWouldBeOverThreeHoursLate() {
        WeatherDisruptionService weather = service(false);
        weather.applyBulletin(ban("CHQ", DEPARTURE.plusHours(1), DEPARTURE.plusHours(3).plusMinutes(1), null));

        assertEquals(Map.of("T1", Action.CANCEL), weather.applyBulletin(
                ban("CHQ", DEPARTURE.minusMinutes(30), DEPARTURE.plusHours(1), null)));

        assertEquals(TripStatus.CANCELLED, trip.getStatus());
    }

    @Test
    void sameBanTwiceChangesNothing() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin ban = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null);
        weather.applyBulletin(ban);

        assertTrue(weather.applyBulletin(ban).isEmpty());
    }

    @Test
    void revisionThatLiftsTheBanRestoresTheOriginalDeparture() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin first = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null);
        weather.applyBulletin(first);

        // Η αναθεώρηση λήγει πριν την αρχική ώρα αναχώρησης (BR-054).
        Map<String, Action> result = weather.applyBulletin(
                ban("CHQ", DEPARTURE.minusHours(3), DEPARTURE.minusHours(1), first.getBulletinId()));

        assertEquals(Map.of("T1", Action.RESTORE), result);
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
    }

    @Test
    void smallShipIsCancelledFromSevenBeaufort() throws Exception {
        confirmedBooking();
        WeatherDisruptionService weather = service(true);

        assertTrue(weather.applyBulletin(wind(6)).isEmpty());
        assertEquals(Map.of("T1", Action.CANCEL), weather.applyBulletin(wind(7)));
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        assertEquals(1, payments.refunds);
    }

    @Test
    void conventionalShipOnlyWarnsFromEightBeaufort() throws Exception {
        confirmedBooking();
        WeatherDisruptionService weather = service(false);

        assertTrue(weather.applyBulletin(wind(7)).isEmpty());
        WeatherBulletin strong = wind(8);
        assertEquals(Map.of("T1", Action.WARN), weather.applyBulletin(strong));
        assertTrue(weather.applyBulletin(strong).isEmpty());      // το ίδιο δελτίο δεν ξαναειδοποιεί
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());     // η απόφαση μένει στον καπετάνιο
        assertEquals(1, inApp.sent().size());
    }

    @Test
    void forecastAtTheArrivalPortCountsAtTheArrivalTime() throws Exception {
        confirmedBooking();
        WeatherDisruptionService weather = service(false);

        assertTrue(weather.applyBulletin(wind("PIR", DEPARTURE, 9)).isEmpty());     // στον Πειραιά ώρα αναχώρησης
        assertEquals(Map.of("T1", Action.WARN),
                weather.applyBulletin(wind("PIR", trip.getArrivalDateTime(), 8)));  // ώρα άφιξης (G304)
    }

    @Test
    void smallShipIsCancelledByAStrongForecastAtEitherPort() {
        assertEquals(Map.of("T1", Action.CANCEL),
                service(true).applyBulletin(wind("PIR", trip.getArrivalDateTime(), 7)));   // G144
    }

    @Test
    void decisionsThatSendAMessageNeedAReason() {
        assertThrows(IllegalArgumentException.class, () -> WeatherDecision.cancel(null));
        assertThrows(IllegalArgumentException.class, () -> WeatherDecision.warn(" "));
    }

    @Test
    void bulletinForAnotherPortOrAfterCancellationHasNoEffect() {
        WeatherDisruptionService weather = service(false);
        assertTrue(weather.applyBulletin(ban("PIR", DEPARTURE.minusHours(1), DEPARTURE.plusHours(5), null))
                .isEmpty());
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());

        trip.cancel("Βλάβη");
        assertTrue(weather.applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null))
                .isEmpty());
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
    }

    @Test
    void equalTimestampSupersedeChainLeavesNoPhantomBan() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin b1 = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null);
        weather.applyBulletin(b1);

        WeatherBulletin b2 = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), b1.getBulletinId());
        WeatherBulletin b3 = ban("CHQ", DEPARTURE.minusHours(3), DEPARTURE.minusHours(1), b2.getBulletinId());
        weather.applyBulletins(List.of(b3, b2));

        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
    }

    @Test
    void cyclicSupersedesChainIsRejected() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin b1 = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), "B2");
        WeatherBulletin b2 = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), b1.getBulletinId());
        WeatherBulletin b1Cycle = new WeatherBulletin("B1", "CHQ", DEPARTURE.minusHours(4),
                gr.tuc.tuclines.model.operations.WeatherBulletinKind.SAILING_BAN,
                DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null, b2.getBulletinId());
        WeatherBulletin b2Cycle = new WeatherBulletin("B2", "CHQ", DEPARTURE.minusHours(3),
                gr.tuc.tuclines.model.operations.WeatherBulletinKind.SAILING_BAN,
                DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null, b1Cycle.getBulletinId());

        assertThrows(IllegalArgumentException.class, () -> weather.applyBulletins(List.of(b1Cycle, b2Cycle)));
    }

    @Test
    void lateIntermediateRevisionReEvaluatesDescendantAndRestoresTrip() {
        WeatherDisruptionService weather = service(false);
        WeatherBulletin b1 = ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(2), null);
        weather.applyBulletin(b1);
        assertEquals(TripStatus.DELAYED, trip.getStatus());

        WeatherBulletin b3 = ban("CHQ", DEPARTURE.minusHours(3), DEPARTURE.minusHours(1), "B2-MID");
        weather.applyBulletin(b3);
        assertEquals(TripStatus.DELAYED, trip.getStatus());     // το B1 δεν είχε σημειωθεί ακόμη ως superseded

        WeatherBulletin b2 = new WeatherBulletin("B2-MID", "CHQ", DEPARTURE.minusHours(2),
                gr.tuc.tuclines.model.operations.WeatherBulletinKind.SAILING_BAN,
                DEPARTURE.minusHours(1), DEPARTURE.plusHours(1), null, b1.getBulletinId());
        Map<String, Action> result = weather.applyBulletin(b2);

        assertEquals(Map.of("T1", Action.RESTORE), result);
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
        assertTrue(weather.applyBulletin(b2).isEmpty());
    }

    // ---------------- FR-54: ακύρωση από τον διαχειριστή ----------------

    @Test
    void adminCancelsATripWithAReasonAndEveryoneIsRefunded() throws Exception {
        PendingBooking booking = confirmedBooking();
        WeatherDisruptionService disruptions = service(false);
        TripCancellationService admin = cancellations(disruptions, "admin");

        assertThrows(IllegalArgumentException.class, () -> admin.cancel("T1", " "));
        assertThrows(IllegalArgumentException.class, () -> admin.cancel("T9", "Βλάβη"));
        assertThrows(IllegalStateException.class, () -> cancellations(disruptions, "nikos").cancel("T1", "Βλάβη"));
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());

        assertEquals("Το δρομολόγιο T1 ακυρώθηκε.", admin.cancel("T1", "Βλάβη μηχανής"));

        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        assertEquals("Βλάβη μηχανής", trip.getCancellationReason());
        assertEquals(booking.quote().totalAmount(), payments.lastRefund);
        assertEquals(BookingStatus.CANCELLED,
                daos.getBookingDAO().findById(booking.bookingCode()).orElseThrow().getStatus());
        assertEquals(1, inApp.sent().size());
        assertThrows(IllegalStateException.class, () -> admin.cancel("T1", "Ξανά"));
    }

    @Test
    void failedRefundOfAnAdminCancellationIsKeptForRetry() throws Exception {
        PendingBooking booking = confirmedBooking();
        payments.rejectNextRefund = true;
        WeatherDisruptionService disruptions = service(false);

        String message = cancellations(disruptions, "admin").cancel("T1", "Βλάβη");

        assertEquals("Το δρομολόγιο T1 ακυρώθηκε. Επιστροφές σε εκκρεμότητα: 1.", message);
        assertEquals(List.of(booking.bookingCode()), disruptions.retryFailedRefunds());
    }

    private TripCancellationService cancellations(WeatherDisruptionService disruptions, String user) {
        daos.getUserDAO().save("admin", new gr.tuc.tuclines.model.users.Admin("admin", "x", "ADM-1"));
        AgencyRequestService agencies = new AgencyRequestService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new gr.tuc.tuclines.policy.StandardRefundPolicy(),
                new gr.tuc.tuclines.policy.ArrivalOrderPolicy());
        return new TripCancellationService(daos, () -> user, disruptions, agencies);
    }
}
