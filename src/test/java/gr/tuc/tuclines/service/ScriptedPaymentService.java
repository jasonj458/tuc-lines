package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
    /** Αν true, κάθε επιστροφή απορρίπτεται μέχρι να ξαναγίνει false. */
    boolean rejectRefunds;
    /** Αν true, η επιστροφή εκτελείται αλλά χάνεται η απάντηση. */
    boolean loseNextRefundResponse;

    /** Προαιρετικές τιμές μίας χρήσης για δοκιμές άκυρων ή οριακών αποδείξεων. */
    String nextChargeTransactionId;
    LocalDateTime nextChargePaidAt;
    String nextRefundTransactionId;

    int charges;
    int refunds;
    BigDecimal lastCharge;      // ποσό της τελευταίας επιτυχημένης χρέωσης
    BigDecimal lastRefund;      // ποσό της τελευταίας επιστροφής
    private final Set<UUID> attempts = new HashSet<>();
    private final java.util.Map<UUID, PaymentReceipt> chargeReceipts = new java.util.HashMap<>();
    private final java.util.Map<UUID, RefundReceipt> refundReceipts = new java.util.HashMap<>();

    @Override
    public PaymentReceipt charge(PaymentRequest request, UUID attemptId) {
        PaymentReceipt existing = chargeReceipts.get(attemptId);
        if (existing != null) {
            return existing;
        }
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
        String transactionId = nextChargeTransactionId != null ? nextChargeTransactionId : "TXN-" + attemptId;
        nextChargeTransactionId = null;
        LocalDateTime paidAt = nextChargePaidAt != null ? nextChargePaidAt : SystemClock.getInstance().now();
        nextChargePaidAt = null;
        PaymentReceipt receipt = new PaymentReceipt(transactionId, request.bookingCode(), request.amount(),
                request.method(), status, paidAt);
        if (status == TransactionStatus.SUCCEEDED || status == TransactionStatus.FAILED) {
            chargeReceipts.put(attemptId, receipt);
        }
        return receipt;
    }

    @Override
    public RefundReceipt refund(RefundRequest request, UUID attemptId) throws BookingException {
        RefundReceipt existing = refundReceipts.get(attemptId);
        if (existing != null) {
            return existing;
        }
        attempts.add(attemptId);
        if (rejectRefunds || rejectNextRefund) {
            rejectNextRefund = false;
            throw new BookingException("άρνηση", BookingException.Reason.PAYMENT_FAILED);
        }
        refunds++;
        lastRefund = request.amount();
        String transactionId = nextRefundTransactionId != null ? nextRefundTransactionId : "RFD-" + attemptId;
        nextRefundTransactionId = null;
        RefundReceipt receipt = new RefundReceipt(transactionId, request.bookingCode(), request.amount(),
                TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
        refundReceipts.put(attemptId, receipt);
        if (loseNextRefundResponse) {
            loseNextRefundResponse = false;
            throw new IllegalStateException("timeout after refund");
        }
        return receipt;
    }

    @Override
    public boolean hasNoPaymentEffect(UUID attemptId) throws BookingException {
        return confirmsNoEffect && attempts.contains(attemptId);
    }
}
