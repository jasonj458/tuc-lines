package gr.tuc.tuclines.interfaces;

import java.util.List;

/**
 * Η απάντηση του {@code POST /agency-service/sales-events}: {@code {stored, duplicates, unknownSailing}}.
 *
 * <p>Τα {@code duplicates} είναι eventId που είχαν ήδη σταλεί: μετά από retry σημαίνουν ότι η
 * προηγούμενη αποστολή πέτυχε. Τα {@code unknownSailing} είναι μόνιμο λάθος και δεν
 * ξαναστέλνονται.</p>
 *
 * @param stored         πόσες δηλώσεις αποθηκεύτηκαν
 * @param duplicates     τα eventId που είχαν ήδη σταλεί
 * @param unknownSailing τα eventId με άγνωστο sailingId
 */
public record SalesEventsReport(int stored, List<String> duplicates, List<String> unknownSailing) {

    public SalesEventsReport {
        if (stored < 0) {
            throw new IllegalArgumentException("stored must not be negative: " + stored);
        }
        duplicates = duplicates == null ? List.of() : List.copyOf(duplicates);
        unknownSailing = unknownSailing == null ? List.of() : List.copyOf(unknownSailing);
    }

    /** {@code true} όταν καταμετρήθηκαν όλες οι δηλώσεις της παρτίδας. */
    public boolean isComplete(int submittedCount) {
        return (long) stored + duplicates.size() == submittedCount && unknownSailing.isEmpty();
    }
}
