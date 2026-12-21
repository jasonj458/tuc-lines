package gr.tuc.tuclines.service.stub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.users.PaymentMethodType;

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

    private record Refunded(String reason, RefundReceipt receipt) {}

    private final Map<UUID, PaymentReceipt> charges = new HashMap<>();
    private final Map<UUID, Refunded> refunds = new HashMap<>();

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
    public synchronized void restore(Booking booking, PaymentMethodType method) {
        for (var payment : booking.getPayments()) {
            String id = payment.getTransactionId();
            if (id.matches("TXN-[0-9]{1,9}")) {
                chargeSequence = Math.max(chargeSequence, Integer.parseInt(id.substring(4)));
            } else if (id.matches("RFD-[0-9]{1,9}")) {
                refundSequence = Math.max(refundSequence, Integer.parseInt(id.substring(4)));
            }
        }
    }

    @Override
    public synchronized PaymentReceipt charge(PaymentRequest request, UUID attemptId) throws BookingException {
        if (request == null || attemptId == null || refunds.containsKey(attemptId)) {
            throw invalidAttempt();
        }
        PaymentReceipt existing = charges.get(attemptId);
        if (existing != null) {
            if (!existing.bookingCode().equals(request.bookingCode())
                    || existing.amount().compareTo(request.amount()) != 0
                    || existing.method() != request.method()) {
                throw invalidAttempt();
            }
            return existing;
        }
        PaymentReceipt receipt = new PaymentReceipt("TXN-" + (++chargeSequence), request.bookingCode(),
                money(request.amount()), request.method(), TransactionStatus.SUCCEEDED, LocalDateTime.now(clock));
        charges.put(attemptId, receipt);
        return receipt;
    }

    @Override
    public synchronized RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException {
        if (request == null || attemptId == null || charges.containsKey(attemptId)) {
            throw invalidAttempt();
        }
        Refunded existing = refunds.get(attemptId);
        if (existing != null) {
            RefundReceipt receipt = existing.receipt();
            if (!receipt.bookingCode().equals(request.bookingCode())
                    || receipt.amount().compareTo(request.amount()) != 0
                    || !existing.reason().equals(request.reason())) {
                throw invalidAttempt();
            }
            return receipt;
        }
        RefundReceipt receipt = new RefundReceipt("RFD-" + (++refundSequence), request.bookingCode(),
                money(request.amount()), TransactionStatus.SUCCEEDED, LocalDateTime.now(clock));
        refunds.put(attemptId, new Refunded(request.reason(), receipt));
        return receipt;
    }

    /**
     * Το stub εγκρίνει κάθε έγκυρη προσπάθεια. Για άγνωστο ID δεν έχει επιβεβαίωση
     * απόρριψης ή αντιλογισμού.
     */
    @Override
    public boolean hasNoPaymentEffect(UUID attemptId) {
        return false;
    }

    private static BookingException invalidAttempt() {
        return new BookingException("Άκυρη προσπάθεια ή επανάχρηση ID για άλλη συναλλαγή.",
                BookingException.Reason.INVALID_REQUEST);
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
