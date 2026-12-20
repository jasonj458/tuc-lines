package gr.tuc.tuclines.integration;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.interfaces.SeatAssignment;

/**
 * Adapter (GoF): στέλνει αποτελέσματα αιτημάτων και δηλώσεις πωλήσεων στο Agency Service (§3.3 και §3.4).
 *
 * <p>Η υπηρεσία είναι ανεκτική σε επαναποστολή: ίδιο requestId αντικαθιστά το αποτέλεσμα και ίδιο
 * eventId αγνοείται ως «duplicate». Γι' αυτό μια άκυρη απάντηση μετράει ως προσωρινή βλάβη και ο καλών
 * ξαναστέλνει την ίδια παρτίδα με τα ίδια IDs, και ελέγχει την αναφορά (ResultsReport,
 * SalesEventsReport). Οι επαναλήψεις είναι δουλειά του καλούντα.</p>
 */
public class MockSalesEventSender implements SalesEventSender {

    private static final String WHAT = "Το Agency Service";

    private final MockServerClient client;

    public MockSalesEventSender(MockServerClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public ResultsReport postResults(List<AgencyRequestResult> results) throws IntegrationException {
        Objects.requireNonNull(results, "results");
        List<Object> items = new ArrayList<>();
        for (AgencyRequestResult result : results) {
            items.add(toJson(result));
        }
        String reply;
        try {
            reply = client.postResults(SimpleJson.write(Map.of("results", items)));
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
        try {
            Map<String, Object> report = MockReplies.object(reply);
            return new ResultsReport(MockReplies.integer(report, "stored"),
                    MockReplies.texts(report, "unknownRequestIds"), MockReplies.texts(report, "errors"));
        } catch (RuntimeException e) {
            throw MockReplies.invalid("αποτελεσμάτων", e);
        }
    }

    @Override
    public SalesEventsReport postSalesEvents(List<SalesEvent> events) throws IntegrationException {
        Objects.requireNonNull(events, "events");
        List<Object> items = new ArrayList<>();
        for (SalesEvent event : events) {
            items.add(toJson(event));
        }
        String reply;
        try {
            reply = client.postSalesEvents(SimpleJson.write(Map.of("events", items)));
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
        try {
            Map<String, Object> report = MockReplies.object(reply);
            return new SalesEventsReport(MockReplies.integer(report, "stored"),
                    MockReplies.texts(report, "duplicates"), MockReplies.texts(report, "unknownSailing"));
        } catch (RuntimeException e) {
            throw MockReplies.invalid("δηλώσεων πωλήσεων", e);
        }
    }

    /** Τα προαιρετικά πεδία (null) δεν στέλνονται καθόλου. */
    private static Map<String, Object> toJson(AgencyRequestResult result) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("requestId", result.requestId());
        json.put("status", result.status().name());
        if (result.processedAt() != null) {
            json.put("processedAt", MockReplies.time(result.processedAt()));
        }
        if (result.reason() != null) {
            json.put("reason", result.reason());
        }
        if (result.bookingCode() != null) {
            json.put("bookingCode", result.bookingCode());
        }
        if (result.netAmount() != null) {
            json.put("netAmount", money(result.netAmount()));
        }
        if (result.walletBalance() != null) {
            json.put("walletBalance", money(result.walletBalance()));
        }
        if (!result.assignments().isEmpty()) {
            List<Object> assignments = new ArrayList<>();
            for (SeatAssignment seat : result.assignments()) {
                Map<String, Object> item = new LinkedHashMap<>();
                putIfPresent(item, "passengerIndex", seat.passengerIndex());
                putIfPresent(item, "accommodationIndex", seat.accommodationIndex());
                putIfPresent(item, "unit", seat.unit());
                item.put("seat", seat.seat());
                assignments.add(item);
            }
            json.put("assignments", assignments);
        }
        return json;
    }

    private static Map<String, Object> toJson(SalesEvent event) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("eventId", event.eventId());
        json.put("occurredAt", MockReplies.time(event.occurredAt()));
        json.put("type", event.type());
        json.put("sailingId", event.sailingId());
        json.put("channel", event.channel().name());
        List<Object> items = new ArrayList<>();
        for (SalesItem item : event.items()) {
            items.add(Map.of("category", item.category(), "quantity", item.quantity()));
        }
        json.put("items", items);
        return json;
    }

    /** Δύο δεκαδικά, χωρίς εκθετική μορφή (το BigDecimal.toString μπορεί να γράψει 1E+3). */
    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private static void putIfPresent(Map<String, Object> json, String key, Integer value) {
        if (value != null) {
            json.put(key, value);
        }
    }
}
