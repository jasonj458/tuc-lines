package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.BookingStatus;

/**
 * Σύνοψη κράτησης για λίστες και οθόνες του GUI.
 *
 * @param bookingCode    ο κωδικός της κράτησης
 * @param status         η κατάσταση της κράτησης
 * @param passengerCount το πλήθος των επιβατών
 * @param totalAmount    το συνολικό ποσό
 * @param updatedAt      η ώρα της τελευταίας αλλαγής
 */
public record BookingSummary(
        String bookingCode,
        BookingStatus status,
        int passengerCount,
        BigDecimal totalAmount,
        LocalDateTime updatedAt) {

    public BookingSummary {
        Objects.requireNonNull(bookingCode, "bookingCode");
        Objects.requireNonNull(status, "status");
        if (passengerCount < 0) {
            throw new IllegalArgumentException("passengerCount must be >= 0");
        }
        Objects.requireNonNull(totalAmount, "totalAmount");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }
}
