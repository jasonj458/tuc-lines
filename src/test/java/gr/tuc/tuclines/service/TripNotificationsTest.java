package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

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
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.notification.NotificationChannel;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

/** L10: ειδοποιήσεις σε αλλαγή κατάστασης δρομολογίου και πλήρης επιστροφή σε ακύρωση. */
class TripNotificationsTest {

    private InMemoryDAOFactory daos;
    private Trip trip;
    private ScriptedPaymentService payments;
    private BookingLifecycleService lifecycle;
    private SimulatedChannel email;
    private SimulatedChannel inApp;
    private TripNotifier notifier;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        trip = daos.getTripDAO().findById("T1").orElseThrow();
        daos.getUserDAO().save("maria", new Customer("maria", "x", "Μαρία", "maria@example.com", null, null,
                ChannelType.EMAIL));
        daos.getUserDAO().save("nikos", new Customer("nikos", "x", "Νίκος", null, null, null, null));
        payments = new ScriptedPaymentService();
        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), payments, new StandardRefundPolicy());
        email = new SimulatedChannel();
        inApp = new SimulatedChannel();
        notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.EMAIL, email, ChannelType.IN_APP, inApp));
        notifier.watch(daos.getTripDAO());
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    private PendingBooking confirmedBookingFor(String username) throws Exception {
        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), username,
                List.of(ServiceFixtures.adult("Επιβάτης", SeatCategory.DECK)), List.of(), null));
        lifecycle.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
        return pending;
    }

    @Test
    void delayNotifiesEveryConfirmedPassengerOnTheirOwnChannel() throws Exception {
        confirmedBookingFor("maria");
        confirmedBookingFor("nikos");
        lifecycle.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Απλήρωτη", SeatCategory.DECK)), List.of(), null));   // PENDING: όχι

        trip.delay(ServiceFixtures.DEPARTURE.plusHours(2));

        assertEquals(1, email.sent().size());                       // η Μαρία προτιμά email
        assertEquals(1, inApp.sent().size());                       // ο Νίκος δεν δήλωσε: μέσα στην εφαρμογή
        Notification n = email.sent().get(0);
        assertEquals(NotificationStatus.SENT, n.getStatus());
        assertSame(trip, n.getTrip());
        assertTrue(n.getMessage().contains("05/07 23:00"));
        assertEquals(2, daos.getNotificationDAO().findAll().size());
    }

    @Test
    void channelFailureIsRecordedAndDoesNotStopTheOthers() throws Exception {
        NotificationChannel broken = n -> {
            throw new IllegalStateException("SMTP down");
        };
        notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(),
                Map.of(ChannelType.EMAIL, broken, ChannelType.IN_APP, inApp));
        confirmedBookingFor("maria");
        confirmedBookingFor("nikos");

        List<Notification> created = notifier.notifyPassengers(trip, "Πιθανή διαταραχή λόγω καιρού.");

        assertEquals(List.of(NotificationStatus.FAILED, NotificationStatus.SENT),
                created.stream().map(Notification::getStatus).toList());
        assertEquals(1, inApp.sent().size());
    }

    @Test
    void openingCheckInSendsNothing() throws Exception {
        confirmedBookingFor("maria");
        trip.openCheckIn();
        assertTrue(email.sent().isEmpty());
    }

    @Test
    void cancelledTripNotifiesAndRefundsEverythingInFull() throws Exception {
        PendingBooking maria = confirmedBookingFor("maria");
        PendingBooking nikos = confirmedBookingFor("nikos");

        trip.cancel("Απαγορευτικό απόπλου");
        List<String> failed = lifecycle.refundCancelledTrip(trip);

        assertEquals(List.of(), failed);
        assertTrue(email.sent().get(0).getMessage().contains("Απαγορευτικό απόπλου"));
        assertEquals(BookingStatus.CANCELLED,
                daos.getBookingDAO().findById(maria.bookingCode()).orElseThrow().getStatus());
        assertEquals(BookingStatus.CANCELLED,
                daos.getBookingDAO().findById(nikos.bookingCode()).orElseThrow().getStatus());
        assertEquals(2, payments.refunds);
        assertEquals(new BigDecimal("43.50"), payments.lastRefund);  // 100%, και το τέλος υπηρεσίας
    }

    @Test
    void refundOnlyForCancelledTrips() {
        assertThrows(IllegalStateException.class, () -> lifecycle.refundCancelledTrip(trip));
    }
}
