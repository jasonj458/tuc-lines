package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.simulation.SystemClock;

/** Πάροχος πληρωμών για tests: το test ορίζει πώς απαντά η επόμενη χρέωση. */
final class ScriptedPaymentService implements PaymentService {

    /** Η απάντηση της επόμενης χρέωσης· SUCCEEDED από προεπιλογή. */
    TransactionStatus nextCharge = TransactionStatus.SUCCEEDED;
    /** Αν true, η επόμενη χρέωση «κόβεται» (π.χ. timeout) χωρίς απάντηση. */
    boolean crashNextCharge;
    /** Αν true, ο πάροχος επιβεβαιώνει ότι οι αβέβαιες προσπάθειες δεν μετέφεραν χρήματα. */
    boolean confirmsNoEffect;

    /** Αν true, ο πάροχος αρνείται οριστικά την επόμενη επιστροφή. */
    boolean rejectNextRefund;

    int charges;
    int refunds;
    BigDecimal lastCharge;      // ποσό της τελευταίας επιτυχημένης χρέωσης
    BigDecimal lastRefund;      // ποσό της τελευταίας επιστροφής
    private final Set<UUID> attempts = new HashSet<>();

    @Override
    public PaymentReceipt charge(PaymentRequest request, UUID attemptId) {
        attempts.add(attemptId);
        if (crashNextCharge) {
            crashNextCharge = false;
            throw new IllegalStateException("timeout");
        }
        TransactionStatus status = nextCharge;
        nextCharge = TransactionStatus.SUCCEEDED;
        if (status == TransactionStatus.SUCCEEDED) {
            charges++;
            lastCharge = request.amount();
        }
        return new PaymentReceipt("TXN-" + attemptId, request.bookingCode(), request.amount(), request.method(),
                status, SystemClock.getInstance().now());
    }

    @Override
    public RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException {
        if (rejectNextRefund) {
            rejectNextRefund = false;
            throw new BookingException("άρνηση", BookingException.Reason.PAYMENT_FAILED);
        }
        refunds++;
        lastRefund = request.amount();
        return new RefundReceipt("RFD-" + attemptId, request.bookingCode(), request.amount(),
                TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
    }

    @Override
    public boolean hasNoPaymentEffect(UUID attemptId) throws BookingException {
        return confirmsNoEffect && attempts.contains(attemptId);
    }
}
