package gr.tuc.plh302.mock;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Java wrapper του mock server των εξωτερικών υπηρεσιών του έργου ΠΛΗ302 – TUC Lines
 * (τεκμηρίωση: {@code <baseUrl>/docs}).
 * <p>
 * Ο client είναι σκόπιμα «χαμηλού επιπέδου»: κάθε μέθοδος κάνει <b>μία</b> κλήση HTTP και
 * επιστρέφει το σώμα της απάντησης όπως το στέλνει ο server (JSON, XML ή κείμενο), χωρίς
 * μετατροπή σε αντικείμενα, χωρίς έλεγχο εγκυρότητας και χωρίς επαναλήψεις. Οι ημερομηνίες
 * δίνονται ως κείμενο, στη μορφή που περιμένει η κάθε υπηρεσία.
 * <p>
 * Το σύστημά σας δεν πρέπει να εξαρτάται από αυτή τη διεπαφή: ορίστε τις δικές σας διεπαφές
 * (π.χ. υπηρεσία καιρού που επιστρέφει δελτία) και προσαρμόστε τον client σε αυτές.
 * Προσέξτε ότι ο server προσομοιώνει σφάλματα: μη διαθεσιμότητα (503/500) και απαντήσεις 200
 * με κομμένο ή άκυρο περιεχόμενο.
 */
public class MockServerClient {

    public static final String DEFAULT_URL = "http://147.27.70.44:8000";

    private final String baseUrl;
    private final String apiKey;
    private final Duration timeout;
    private final HttpClient http;

    /**
     * @param baseUrl        π.χ. {@link #DEFAULT_URL}
     * @param apiKey         το κλειδί της ομάδας (κεφαλίδα X-Api-Key)
     * @param timeoutSeconds μέγιστη αναμονή κάθε κλήσης
     */
    public MockServerClient(String baseUrl, String apiKey, int timeoutSeconds) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.timeout = Duration.ofSeconds(Math.max(1, timeoutSeconds));
        // HTTP/1.1: ο server δεν δέχεται το αίτημα αναβάθμισης σε HTTP/2
        this.http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(this.timeout).build();
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    // ------------------------------------------------------------------ Agency Service

    /**
     * Αιτήματα πρακτορείων που δημιουργήθηκαν στο διάστημα (from, to] (το πολύ 336 ώρες).
     * @param fromIso π.χ. "2027-07-05T00:00:00" (αποκλείεται)
     * @param toIso   π.χ. "2027-07-05T01:00:00" (περιλαμβάνεται)
     * @return JSON: {"from", "to", "count", "requests": [ ... ]}
     */
    public String getAgencyRequests(String fromIso, String toIso) throws MockServerException {
        return send("GET", "/agency-service/requests", query("from", fromIso, "to", toIso), null, true);
    }

    /** Όπως {@link #getAgencyRequests(String, String)}, μόνο για ένα πρακτορείο. */
    public String getAgencyRequests(String fromIso, String toIso, String agencyCode) throws MockServerException {
        return send("GET", "/agency-service/requests", query("from", fromIso, "to", toIso, "agency", agencyCode), null, true);
    }

    /**
     * Τα δρομολόγια στα οποία αναφέρονται τα αιτήματα (από τα πρότυπα του παλιού προγράμματος).
     * @param startDate "yyyy-MM-dd" ή null (ημέρα D+0)
     * @param endDate   "yyyy-MM-dd" ή null (τέλος της προσομοίωσης)
     * @return JSON: {"start", "end", "count", "sailings": [ ... ]}
     */
    public String getTimetable(String startDate, String endDate) throws MockServerException {
        return send("GET", "/agency-service/timetable", query("start", startDate, "end", endDate), null, true);
    }

    /**
     * Υποβολή αποτελεσμάτων επεξεργασίας αιτημάτων.
     * @param resultsJson {"results": [{"requestId", "status": "ACCEPTED"|"REJECTED", "reason", ...}]}
     * @return JSON: {"stored", "unknownRequestIds", "errors"}
     */
    public String postResults(String resultsJson) throws MockServerException {
        return send("POST", "/agency-service/results", null, resultsJson, true);
    }

    /** Τα αποτελέσματα που έχει υποβάλει η ομάδα (JSON). */
    public String getResults() throws MockServerException {
        return send("GET", "/agency-service/results", null, null, true);
    }

    /**
     * Δήλωση πωλήσεων και ακυρώσεων εκτός πρακτορείων (ιστότοπος, εκδοτήριο).
     * @param eventsJson {"events": [{"eventId", "occurredAt", "type", "sailingId", "channel", "items"}]}
     * @return JSON: {"stored", "duplicates", "unknownSailing"}
     */
    public String postSalesEvents(String eventsJson) throws MockServerException {
        return send("POST", "/agency-service/sales-events", null, eventsJson, true);
    }

    /** Οι δηλώσεις πωλήσεων που έχει στείλει η ομάδα (JSON). */
    public String getSalesEvents() throws MockServerException {
        return send("GET", "/agency-service/sales-events", null, null, true);
    }

    // ------------------------------------------------------------------ Weather Service

    /**
     * Πάροχος καιρού «MeteoSub Pro»: δελτία που εκδόθηκαν στο διάστημα (from, to].
     * @param fromIso π.χ. "2027-07-05T00:00:00"
     * @param toIso   π.χ. "2027-07-05T01:00:00"
     * @return JSON: {"provider", "query_from", "query_to", "bulletins": [{"bulletin_id", "port_code",
     *         "issued_at", "kind": "WIND_FORECAST"|"DEPARTURE_BAN", "valid_from", "valid_to", "wind_bft",
     *         "supersedes"}]}
     */
    public String getMeteoBulletins(String fromIso, String toIso) throws MockServerException {
        return send("GET", "/weather/v1/bulletins", query("from", fromIso, "to", toIso), null, true);
    }

    /**
     * Εναλλακτικός πάροχος καιρού (ΕΜΥ): δελτία στο διάστημα (apo, eos].
     * @param apo π.χ. "05/07/2027 00:00" (dd/MM/yyyy HH:mm)
     * @param eos π.χ. "05/07/2027 01:00"
     * @return XML: {@code <deltia><deltio kodikos limani ekdosi eidos="PROGNOSI_ANEMOY"|"APAGOREYSI_APOPLOY"
     *         isxys_apo isxys_eos mpofor antikathista/></deltia>}
     */
    public String getHnmsDeltia(String apo, String eos) throws MockServerException {
        return send("GET", "/hnms/v1/deltia", query("apo", apo, "eos", eos), null, true);
    }

    // ------------------------------------------------------------------ team, scenarios

    /** Στοιχεία της ομάδας, του ενεργού σεναρίου και του προτεινόμενου διαστήματος προσομοίωσης (JSON). */
    public String getTeam() throws MockServerException {
        return send("GET", "/teams/me", null, null, true);
    }

    /** Τα διαθέσιμα σενάρια (JSON array). */
    public String getScenarios() throws MockServerException {
        return send("GET", "/teams/me/scenarios", null, null, true);
    }

    /**
     * Επιλογή σεναρίου· καθαρίζει την τρέχουσα εκτέλεση της ομάδας.
     * @param anchor ημέρα D+0 "yyyy-MM-dd" ή null για την προεπιλογή του σεναρίου
     */
    public String setSession(String scenario, String anchor) throws MockServerException {
        String body = "{\"scenario\":" + SimpleJson.quote(scenario)
                + (anchor == null ? "" : ",\"anchor\":" + SimpleJson.quote(anchor)) + "}";
        return send("PUT", "/teams/me/session", null, body, true);
    }

    /** Νέα εκτέλεση: καθαρίζει αιτήματα, αποτελέσματα, δηλώσεις και μετρητές σφαλμάτων. */
    public String resetRun() throws MockServerException {
        return send("POST", "/teams/me/reset", null, "{}", true);
    }

    // ------------------------------------------------------------------ legacy exports

    /** Λίστα αρχείων εξαγωγής του παλιού προγράμματος (JSON). Δεν απαιτεί κλειδί. */
    public String listLegacyExports() throws MockServerException {
        return send("GET", "/legacy/exports", null, null, false);
    }

    /**
     * Ένα αρχείο εξαγωγής του παλιού προγράμματος (μορφή TUCRES: γραμμές με ';', δεκαδικό κόμμα,
     * ημερομηνίες dd/MM/yyyy). Δεν απαιτεί κλειδί.
     * @param fileName π.χ. "PLOIA.DAT"
     */
    public String getLegacyExport(String fileName) throws MockServerException {
        return send("GET", "/legacy/exports/" + fileName, null, null, false);
    }

    // ------------------------------------------------------------------ HTTP

    private static String[] query(String... keyValues) {
        return keyValues;
    }

    private String send(String method, String path, String[] query, String body, boolean auth) throws MockServerException {
        StringBuilder url = new StringBuilder(baseUrl).append(path);
        if (query != null) {
            char sep = '?';
            for (int i = 0; i + 1 < query.length; i += 2) {
                if (query[i + 1] != null) {
                    url.append(sep).append(query[i]).append('=').append(URLEncoder.encode(query[i + 1], StandardCharsets.UTF_8));
                    sep = '&';
                }
            }
        }
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url.toString())).timeout(timeout)
                .header("Accept", "application/json, application/xml, text/plain");
        if (auth) {
            b.header("X-Api-Key", apiKey);
        }
        if (body != null) {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        try {
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (r.statusCode() < 200 || r.statusCode() >= 300) {
                throw new MockServerException(r.statusCode(), r.body(), method + " " + path + ": HTTP " + r.statusCode());
            }
            return r.body();
        } catch (IOException e) {
            throw new MockServerException(-1, null, method + " " + path + ": " + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " " + e.getMessage()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new MockServerException(-1, null, method + " " + path + ": interrupted");
        }
    }
}
