package gr.tuc.tuclines.service.stub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.TransactionStatus;

/**
 * {@link PaymentService} που εγκρίνει πάντα χρέωση και επιστροφή.
 *
 * <p>Το stub δίνει επιτυχημένες συναλλαγές στο GUI· οι αποτυχίες πληρωμής και το
 * καθολικό (BR-021) ανήκουν στην πραγματική υλοποίηση (L4).</p>
 */
public final class StubPaymentService implements PaymentService {

    private final Clock clock;
    private int chargeSequence;
    private int refundSequence;

    // Οι προσπάθειες που ολοκληρώθηκαν, δηλαδή μετέφεραν χρήματα.
    private final Set<UUID> completedAttempts = new HashSet<>();

    /** Δημιουργεί το stub με το ρολόι του συστήματος. */
    public StubPaymentService() {
        this(Clock.systemDefaultZone());
    }

    /**
     * Δημιουργεί το stub με δεδομένο ρολόι, για ντετερμινιστικά tests.
     *
     * @param clock το ρολόι που χρονοσημειώνει τις συναλλαγές
     */
    public StubPaymentService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public synchronized PaymentReceipt charge(PaymentRequest request) throws BookingException {
        if (request == null) {
            throw new BookingException("Το αίτημα πληρωμής είναι υποχρεωτικό.",
                    BookingException.Reason.INVALID_REQUEST);
        }
        return new PaymentReceipt(
                "TXN-" + (++chargeSequence),
                request.bookingCode(),
                money(request.amount()),
                request.method(),
                TransactionStatus.SUCCEEDED,
                LocalDateTime.now(clock));
    }

    @Override
    public synchronized RefundReceipt refund(RefundRequest request) throws BookingException {
        if (request == null) {
            throw new BookingException("Το αίτημα επιστροφής είναι υποχρεωτικό.",
                    BookingException.Reason.INVALID_REQUEST);
        }
        return new RefundReceipt(
                "RFD-" + (++refundSequence),
                request.bookingCode(),
                money(request.amount()),
                TransactionStatus.SUCCEEDED,
                LocalDateTime.now(clock));
    }

    @Override
    public synchronized PaymentReceipt charge(PaymentRequest request, UUID attemptId) throws BookingException {
        PaymentReceipt receipt = charge(request);
        completedAttempts.add(attemptId);
        return receipt;
    }

    @Override
    public synchronized RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException {
        RefundReceipt receipt = refund(request);
        completedAttempts.add(attemptId);
        return receipt;
    }

    /** Μια προσπάθεια δεν μετέφερε χρήματα μόνο αν δεν ολοκληρώθηκε ποτέ σε αυτό το stub. */
    @Override
    public synchronized boolean hasNoPaymentEffect(UUID attemptId) {
        return !completedAttempts.contains(attemptId);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
