package gr.tuc.tuclines.integration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.IntegrationException;

/**
 * Κοινά βοηθητικά των adapters του mock server: μετατροπή εξαιρέσεων και έλεγχος της δομής των απαντήσεων.
 * Σύμφωνα με τον οδηγό (§5), κομμένη ή άκυρη απάντηση μετράει ως προσωρινή βλάβη: η κλήση ξαναδοκιμάζεται.
 */
final class MockReplies {

    /** Ο server θέλει πάντα δευτερόλεπτα, π.χ. "2027-07-06T13:00:00". */
    static final DateTimeFormatter SERVER_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private MockReplies() {
    }

    /** Το {@code MockServerException} του jar γίνεται δική μας εξαίρεση, με το ίδιο «προσωρινή ή όχι». */
    static IntegrationException failed(String what, MockServerException e) {
        return new IntegrationException(what + " δεν απάντησε: " + e.getMessage(), e.isTransient(), e);
    }

    /** Άκυρη απάντηση (κακό JSON, λάθος δομή): προσωρινή βλάβη. */
    static IntegrationException invalid(String what, RuntimeException e) {
        return new IntegrationException("Άκυρη απάντηση " + what + ": " + e.getMessage(), true, e);
    }

    static Map<String, Object> object(String json) {
        return SimpleJson.parseObject(json);
    }

    /** Το πεδίο πρέπει να υπάρχει και να είναι λίστα. */
    static List<?> list(Map<?, ?> object, String field) {
        Object value = object.get(field);
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("λείπει η λίστα '" + field + "'");
        }
        return (List<?>) value;
    }

    /** Το πεδίο πρέπει να υπάρχει και να είναι αριθμός. */
    static int integer(Map<?, ?> object, String field) {
        Object value = object.get(field);
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException("λείπει ο αριθμός '" + field + "'");
        }
        return Math.toIntExact(((Number) value).longValue());
    }

    /** Μια προαιρετική λίστα κειμένων· τα αντικείμενα μέσα της γίνονται κείμενο. */
    static List<String> texts(Map<?, ?> object, String field) {
        Object value = object.get(field);
        List<String> result = new ArrayList<>();
        if (value instanceof List) {
            for (Object item : (List<?>) value) {
                result.add(String.valueOf(item));
            }
        }
        return result;
    }

    static String text(Map<?, ?> object, String field) {
        Object value = object.get(field);
        return value == null ? null : String.valueOf(value);
    }

    static LocalDateTime time(String value) {
        return LocalDateTime.parse(value);
    }

    static String time(LocalDateTime value) {
        return value.format(SERVER_TIME);
    }
}
