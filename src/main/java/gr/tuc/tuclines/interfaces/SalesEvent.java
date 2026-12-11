package gr.tuc.tuclines.interfaces;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Δήλωση πώλησης ή ακύρωσης εκτός πρακτορείου, όπως τη δέχεται το
 * {@code POST /agency-service/sales-events}.
 *
 * @param eventId    το μοναδικό αναγνωριστικό του γεγονότος
 * @param occurredAt η (προσομοιωμένη) ώρα του γεγονότος
 * @param type       ο τύπος, π.χ. {@code SOLD} ή {@code CANCELLED}
 * @param sailingId  το αναγνωριστικό του δρομολογίου
 * @param channel    το κανάλι πώλησης
 * @param items      οι κατηγορίες και τα πλήθη
 */
public record SalesEvent(
        String eventId,
        LocalDateTime occurredAt,
        String type,
        String sailingId,
        Channel channel,
        List<SalesItem> items) {

    /** Το κανάλι από το οποίο έγινε η πώληση. */
    public enum Channel {
        WEB,
        TICKET_OFFICE
    }

    public SalesEvent {
        Objects.requireNonNull(eventId, "eventId");
        if (eventId.isBlank()) {
            throw new IllegalArgumentException("eventId must not be blank");
        }
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (!"SOLD".equals(type) && !"CANCELLED".equals(type)) {
            throw new IllegalArgumentException("Expected SOLD or CANCELLED");
        }
        Objects.requireNonNull(sailingId, "sailingId");
        if (sailingId.isBlank()) {
            throw new IllegalArgumentException("sailingId must not be blank");
        }
        Objects.requireNonNull(channel, "channel");
        items = List.copyOf(Objects.requireNonNull(items, "items"));
    }
}
