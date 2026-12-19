package gr.tuc.tuclines.model.booking;

import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.PaymentMethod;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

/**
 * Μία κίνηση χρημάτων (Σχ. 8.3): χρέωση, επιστροφή, αντιλογισμός, κίνηση wallet.
 * Ξεκινά PENDING και γίνεται SUCCEEDED ή FAILED.
 */
public class Payment {

    private final String transactionId;
    private final TransactionType transactionType;
    private final BigDecimal amount;
    private final LocalDateTime timestamp;
    private String gatewayName;      // [0..1]
    private String bankReference;    // [0..1]
    private String reason;           // [0..1]
    private TransactionStatus status = TransactionStatus.PENDING;

    // Προαιρετικές συσχετίσεις [0..1] του διαγράμματος.
    private Booking booking;               // Booking 0..1 -- 0..* Payment «settled by»
    private AgencyWallet wallet;           // AgencyWallet 0..1 -- 0..* Payment «records»
    private PaymentMethod paymentMethod;   // PaymentMethod 0..1 -- 0..* Payment «used in»
    private Payment reverses;              // Payment 0..1 -- 0..1 Payment «reverses»

    public Payment(String transactionId, TransactionType transactionType, BigDecimal amount, LocalDateTime timestamp) {
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId is required");
        this.transactionType = Objects.requireNonNull(transactionType, "transactionType is required");
        this.amount = Objects.requireNonNull(amount, "amount is required");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp is required");
    }

    /** Από PENDING η πληρωμή γίνεται SUCCEEDED ή FAILED· μετά δεν αλλάζει ξανά. */
    public void setStatus(TransactionStatus status) {
        Objects.requireNonNull(status, "status is required");
        if (this.status != TransactionStatus.PENDING && this.status != status) {
            throw new IllegalStateException("payment " + transactionId + " is already " + this.status);
        }
        this.status = status;
    }

    public void setGatewayName(String gatewayName) { this.gatewayName = gatewayName; }
    public void setBankReference(String bankReference) { this.bankReference = bankReference; }
    public void setReason(String reason) { this.reason = reason; }
    public void setWallet(AgencyWallet wallet) { this.wallet = wallet; }
    public void setPaymentMethod(PaymentMethod paymentMethod) { this.paymentMethod = paymentMethod; }
    /** Αντιλογισμός άλλης πληρωμής: όχι ο εαυτός της και όχι κύκλος (A αντιλογίζει B και B το A). */
    public void setReverses(Payment reverses) {
        if (reverses == this || (reverses != null && reverses.reverses == this)) {
            throw new IllegalArgumentException("a payment cannot reverse itself or its own reversal");
        }
        this.reverses = reverses;
    }

    // Package-private: καλείται μόνο από Booking.addPayment(...).
    void setBooking(Booking booking) { this.booking = booking; }

    public String getTransactionId() { return transactionId; }
    public TransactionType getTransactionType() { return transactionType; }
    public BigDecimal getAmount() { return amount; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public String getGatewayName() { return gatewayName; }
    public String getBankReference() { return bankReference; }
    public String getReason() { return reason; }
    public TransactionStatus getStatus() { return status; }
    public Booking getBooking() { return booking; }
    public AgencyWallet getWallet() { return wallet; }
    public PaymentMethod getPaymentMethod() { return paymentMethod; }
    public Payment getReverses() { return reverses; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return transactionId.equals(((Payment) o).transactionId);
    }

    @Override
    public int hashCode() {
        return transactionId.hashCode();
    }
}
