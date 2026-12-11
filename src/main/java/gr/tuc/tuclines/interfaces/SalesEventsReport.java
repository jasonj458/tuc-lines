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

    /** {@code true} όταν όλες οι δηλώσεις έφτασαν, νέες ή ήδη αποθηκευμένες. */
    public boolean isComplete() {
        return unknownSailing.isEmpty();
    }
}
