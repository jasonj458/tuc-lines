package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Επιβεβαιωμένη κράτηση με τα εισιτήρια που εκδόθηκαν.
 *
 * @param bookingCode   ο κωδικός της κράτησης
 * @param status        η κατάσταση της κράτησης
 * @param ticketNumbers οι αριθμοί των εισιτηρίων
 * @param totalAmount   το συνολικό ποσό που χρεώθηκε
 * @param issuedAt      η ώρα έκδοσης
 */
public record BookingConfirmation(
        String bookingCode,
        BookingStatus status,
        List<String> ticketNumbers,
        BigDecimal totalAmount,
        LocalDateTime issuedAt) {

    public BookingConfirmation {
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(status, "status");
        ticketNumbers = List.copyOf(Objects.requireNonNull(ticketNumbers, "ticketNumbers"));
        Objects.requireNonNull(totalAmount, "totalAmount");
        Objects.requireNonNull(issuedAt, "issuedAt");
    }
}
