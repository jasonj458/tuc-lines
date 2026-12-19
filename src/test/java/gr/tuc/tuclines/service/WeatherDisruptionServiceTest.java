package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        return new WeatherBulletin("B" + nextBulletin++, "CHQ", ServiceFixtures.NOW,
                WeatherBulletinKind.WIND_FORECAST, DEPARTURE.minusHours(6), DEPARTURE.plusHours(6), beaufort, null);
    }

    private PendingBooking confirmedBooking() throws Exception {
        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", DEPARTURE.toLocalDate(),
                "nikos", List.of(ServiceFixtures.adult("Νίκος", SeatCategory.DECK)), List.of(), null));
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
        PendingBooking booking = confirmedBooking();

        Map<String, Action> result = service(false)
                .applyBulletin(ban("CHQ", DEPARTURE.minusHours(1), DEPARTURE.plusHours(4), null));

        assertEquals(Map.of("T1", Action.CANCEL), result);
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        assertEquals(booking.quote().totalAmount(), payments.lastRefund);     // BR-020: πλήρης
        assertEquals(BookingStatus.CANCELLED,
                daos.getBookingDAO().findById(booking.bookingCode()).orElseThrow().getStatus());
        assertEquals(1, inApp.sent().size());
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
        assertEquals(Map.of("T1", Action.WARN), weather.applyBulletin(wind(8)));
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());     // η απόφαση μένει στον καπετάνιο
        assertEquals(1, inApp.sent().size());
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
}
