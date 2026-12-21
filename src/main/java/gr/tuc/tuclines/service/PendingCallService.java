package gr.tuc.tuclines.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;

/** Προβολή και χειροκίνητη επανάληψη ή διεκπεραίωση εκκρεμών κλήσεων εξωτερικών υπηρεσιών (FR-43). */
public final class PendingCallService {

    private final DAOFactory daos;
    private final Supplier<String> session;
    private final BookingLifecycleService bookings;
    private final WeatherDisruptionService weather;
    private final TripNotifier notifier;
    private final SimulationRunner simulation;

    public PendingCallService(DAOFactory daos, Supplier<String> session,
            BookingLifecycleService bookings, WeatherDisruptionService weather,
            TripNotifier notifier, SimulationRunner simulation) {
        this.daos = Objects.requireNonNull(daos, "daos");
        this.session = Objects.requireNonNull(session, "session");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.weather = Objects.requireNonNull(weather, "weather");
        this.notifier = Objects.requireNonNull(notifier, "notifier");
        this.simulation = simulation;
    }

    public synchronized List<PendingServiceCall> listCalls() {
        requireAdmin();
        return daos.getPendingServiceCallDAO().findAll();
    }

    public synchronized String retryCall(String callId) {
        requireAdmin();
        PendingServiceCall call = daos.getPendingServiceCallDAO().findById(callId)
                .orElseThrow(() -> new IllegalArgumentException("Η εκκρεμής κλήση δεν βρέθηκε."));
        if (call.getStatus() == ServiceCallStatus.SUCCEEDED) {
            return "Η κλήση " + callId + " έχει ήδη ολοκληρωθεί.";
        }
        if (call.getStatus() == ServiceCallStatus.ABANDONED) {
            return "Η κλήση χρειάζεται χειροκίνητη διεκπεραίωση.";
        }
        call.setRetryCount(call.getRetryCount() + 1);
        call.setLastAttemptAt(SystemClock.getInstance().now());
        boolean resolved = false;
        String note;
        switch (call.getOperationType()) {
            case "CANCELLED_TRIP_REFUND" -> {
                List<String> recovered = weather.retryFailedRefunds();
                resolved = recovered.contains(call.getPayload()) || bookings.retryCancelledBookingRefund(call.getPayload());
                note = resolved ? "Η επιστροφή ολοκληρώθηκε." : "Η επιστροφή παραμένει σε εκκρεμότητα.";
            }
            case "RECONCILE_PAYMENT" -> {
                try {
                    bookings.reconcileBookingPayment(call.getPayload());
                    resolved = true;
                    note = "Η συναλλαγή επιβεβαιώθηκε/τακτοποιήθηκε.";
                } catch (BookingException e) {
                    note = e.getMessage();
                }
            }
            case "NOSHOW_PORT_FEE_REFUND" -> {
                var booking = daos.getBookingDAO().findById(call.getPayload()).orElse(null);
                if (booking == null) {
                    resolved = true;
                    note = "Η κράτηση δεν υπάρχει πλέον.";
                } else {
                    var noShows = booking.getTickets().stream()
                            .filter(t -> t.getStatus() == gr.tuc.tuclines.model.booking.TicketStatus.NO_SHOW)
                            .toList();
                    bookings.refundNoShowPortFees(booking, noShows);
                    resolved = daos.getPendingServiceCallDAO().findById(callId)
                            .map(c -> c.getStatus() == ServiceCallStatus.SUCCEEDED).orElse(true);
                    note = resolved ? "Η επιστροφή λιμενικών τελών ολοκληρώθηκε."
                            : "Έγινε προσπάθεια επιστροφής λιμενικών τελών.";
                }
            }
            case "POST_AGENCY_RESULTS" -> {
                if (simulation == null) {
                    note = "Δεν υπάρχει σύνδεση με mock server.";
                } else {
                    resolved = simulation.flushAgencyOutbox(new ArrayList<>());
                    note = resolved ? "Τα αποτελέσματα πρακτορείων στάλθηκαν." : "Η αποστολή απέτυχε ξανά.";
                }
            }
            default -> note = "Άγνωστος τύπος λειτουργίας: " + call.getOperationType();
        }
        if (daos.getPendingServiceCallDAO().findById(callId)
                .filter(latest -> latest.getStatus() == ServiceCallStatus.ABANDONED).isPresent()) {
            return "Η υπηρεσία απέρριψε αποτελέσματα που χρειάζονται χειροκίνητο έλεγχο.";
        }
        call.setStatus(resolved ? ServiceCallStatus.SUCCEEDED : ServiceCallStatus.RETRYING);
        daos.getPendingServiceCallDAO().save(callId, call);
        return note;
    }

    public synchronized void markResolved(String callId) {
        requireAdmin();
        PendingServiceCall call = daos.getPendingServiceCallDAO().findById(callId)
                .orElseThrow(() -> new IllegalArgumentException("Η εκκρεμής κλήση δεν βρέθηκε."));
        call.setStatus(ServiceCallStatus.SUCCEEDED);
        call.setLastAttemptAt(SystemClock.getInstance().now());
        daos.getPendingServiceCallDAO().save(callId, call);
    }

    public synchronized int retryFailedNotifications() {
        requireAdmin();
        List<Notification> retried = notifier.retryUnsent();
        return (int) retried.stream().filter(n -> n.getStatus() == NotificationStatus.SENT).count();
    }

    private void requireAdmin() {
        String user = session.get();
        if (user == null || !(daos.getUserDAO().findById(user).orElse(null) instanceof Admin)) {
            throw new IllegalStateException("Απαιτείται σύνδεση διαχειριστή.");
        }
    }
}
