package gr.tuc.tuclines.interfaces;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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

    /** {@code true} όταν καταμετρήθηκαν όλες οι δηλώσεις και τα διπλότυπα ανήκουν στην παρτίδα. */
    public boolean isComplete(List<String> submittedEventIds) {
        Objects.requireNonNull(submittedEventIds, "submittedEventIds");
        if (!unknownSailing.isEmpty() || (long) stored + duplicates.size() != submittedEventIds.size()) {
            return false;
        }
        Map<String, Integer> remaining = new HashMap<>();
        for (String id : submittedEventIds) {
            remaining.merge(id, 1, Integer::sum);
        }
        for (String id : duplicates) {
            if (remaining.merge(id, -1, Integer::sum) < 0) {
                return false;
            }
        }
        return true;
    }
}
