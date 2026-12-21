package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.time.LocalDateTime;
import java.util.UUID;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/**
 * Αποθήκευση και ανάκτηση κρατήσεων, ανεξάρτητα από την τεχνολογία (in-memory, JSON).
 */
public interface BookingDAO {
    record CustomerRecovery(BookingRequest request, Hold hold, LocalDateTime priceValidUntil,
            PaymentMethodType paymentMethod, UUID unresolvedAttempt,
            TransactionType unresolvedType, BigDecimal unresolvedAmount, PaymentReceipt capturedPayment,
            UUID reversalId, String unresolvedReason, String unresolvedOperation,
            List<String> unresolvedTickets, String unresolvedDetail,
            Map<String, PriceQuote.PassengerPrice> unresolvedPrices) {
        public CustomerRecovery {
            unresolvedTickets = unresolvedTickets == null ? List.of() : List.copyOf(unresolvedTickets);
            unresolvedPrices = unresolvedPrices == null ? Map.of() : Map.copyOf(unresolvedPrices);
        }

        public CustomerRecovery(BookingRequest request, Hold hold, LocalDateTime priceValidUntil,
                PaymentMethodType paymentMethod, UUID unresolvedAttempt,
                TransactionType unresolvedType, BigDecimal unresolvedAmount, PaymentReceipt capturedPayment,
                UUID reversalId) {
            this(request, hold, priceValidUntil, paymentMethod, unresolvedAttempt, unresolvedType,
                    unresolvedAmount, capturedPayment, reversalId, null, null, List.of(), null, Map.of());
        }

        public CustomerRecovery(BookingRequest request, Hold hold, LocalDateTime priceValidUntil,
                PaymentMethodType paymentMethod, UUID unresolvedAttempt,
                TransactionType unresolvedType, BigDecimal unresolvedAmount) {
            this(request, hold, priceValidUntil, paymentMethod, unresolvedAttempt, unresolvedType,
                    unresolvedAmount, null, null);
        }

        public CustomerRecovery(BookingRequest request, Hold hold, LocalDateTime priceValidUntil,
                PaymentMethodType paymentMethod, UUID unresolvedAttempt) {
            this(request, hold, priceValidUntil, paymentMethod, unresolvedAttempt, null, null);
        }
    }

    record AgencyRecovery(String agencyRef, Hold hold, Map<Integer, String> passengers, Map<Integer, String> vehicles,
            Map<String, String> cabins, Set<String> withoutSeat) { }

    record AgencyHold(String agencyCode, String bookingCode, AgencyRequestDetails details, Hold hold) { }

    /** Επιστρέφει την κράτηση με κωδικό {@code bookingCode}, αν υπάρχει. */
    Optional<Booking> findById(String bookingCode);

    /** Επιστρέφει όλες τις κρατήσεις με τη σειρά εισαγωγής. */
    List<Booking> findAll();

    /** Αποθηκεύει ή αντικαθιστά την κράτηση με κλειδί {@code bookingCode}. */
    void save(String bookingCode, Booking booking);

    default void saveCustomer(Booking booking, CustomerRecovery recovery) {
        save(booking.getBookingCode(), booking);
    }

    default void beforePayment(Booking booking, CustomerRecovery recovery) { }

    default void saveAgency(Booking booking, AgencyRecovery recovery) {
        save(booking.getBookingCode(), booking);
    }

    default Optional<CustomerRecovery> customerRecovery(String bookingCode) {
        return Optional.empty();
    }

    default Optional<AgencyRecovery> agencyRecovery(String bookingCode) {
        return Optional.empty();
    }

    default List<AgencyHold> agencyHolds() {
        return List.of();
    }

    default void saveAgencyHold(AgencyHold hold) { }

    default void deleteAgencyHold(String bookingCode) { }

    /** Διαγράφει την κράτηση με κωδικό {@code bookingCode}, αν υπάρχει. */
    void delete(String bookingCode);
}
