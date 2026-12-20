package gr.tuc.tuclines.integration;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;

/**
 * Adapter (GoF): το {@link AgencyGateway} πάνω στο Agency Service του mock server.
 *
 * <p>Η ανάκτηση (§3.2) μετατρέπει κάθε αίτημα του JSON σε {@link AgencyRequest}: κωδικός, είδος
 * (RESERVE → BOOK), ώρα δημιουργίας ως ώρα λήψης, κατάσταση RECEIVED και πρακτορείο από τον κωδικό του.
 * Αίτημα με άγνωστο πρακτορείο μένει χωρίς πρακτορείο, για να το απορρίψει η αλυσίδα ελέγχων.
 * Κακοσχηματισμένο αίτημα (χωρίς requestId ή με άγνωστο είδος) δεν επιστρέφεται, όπως ζητά ο οδηγός·
 * καταγράφεται και διαβάζεται με {@link #takeMalformed()}.</p>
 *
 * <p>Το περιεχόμενο κάθε αιτήματος (δρομολόγιο, θέσεις, επιβάτες, ποσό) διαβάζεται από τον
 * {@link AgencyRequestPayload}. Αν είναι ελλιπές, το αίτημα επιστρέφεται με τον λόγο, ώστε να πάρει
 * REJECTED με αιτιολογία.</p>
 *
 * <p>Η αποστολή αποτελεσμάτων και δηλώσεων ανατίθεται στον {@link MockSalesEventSender}.</p>
 */
public class MockAgencyAdapter implements AgencyGateway {

    private static final String WHAT = "Το Agency Service";

    private final MockServerClient client;
    private final AgencyDAO agencies;
    private final MockSalesEventSender sender;
    private final List<String> malformed = new ArrayList<>();

    public MockAgencyAdapter(MockServerClient client, AgencyDAO agencies) {
        this.client = Objects.requireNonNull(client, "client");
        this.agencies = Objects.requireNonNull(agencies, "agencies");
        this.sender = new MockSalesEventSender(client);
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        FetchWindow window = new FetchWindow(fromExclusive, toInclusive);
        try {
            return parse(client.getAgencyRequests(MockReplies.time(window.from()), MockReplies.time(window.to())));
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive,
            String agencyCode) throws IntegrationException {
        FetchWindow window = new FetchWindow(fromExclusive, toInclusive);
        if (agencyCode == null || agencyCode.isBlank()) {
            throw new IllegalArgumentException("agencyCode must not be blank");
        }
        try {
            return parse(client.getAgencyRequests(MockReplies.time(window.from()), MockReplies.time(window.to()),
                    agencyCode));
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
    }

    @Override
    public ResultsReport postResults(List<AgencyRequestResult> results) throws IntegrationException {
        return sender.postResults(results);
    }

    @Override
    public SalesEventsReport postSalesEvents(List<SalesEvent> events) throws IntegrationException {
        return sender.postSalesEvents(events);
    }

    /** Οι περιγραφές των κακοσχηματισμένων αιτημάτων της τελευταίας ανάκτησης· η λίστα αδειάζει. */
    public synchronized List<String> takeMalformed() {
        List<String> taken = List.copyOf(malformed);
        malformed.clear();
        return taken;
    }

    private synchronized List<AgencyRequest> parse(String json) throws IntegrationException {
        try {
            List<?> items = MockReplies.list(MockReplies.object(json), "requests");
            List<ParsedRequest> parsed = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            for (Object item : items) {
                try {
                    if (!(item instanceof Map<?, ?> map)) {
                        throw new IllegalArgumentException("το στοιχείο δεν είναι αντικείμενο");
                    }
                    AgencyRequest request = toRequest(map);
                    parsed.add(new ParsedRequest(request, MockReplies.text(map, "agencyCode")));
                } catch (RuntimeException e) {
                    skipped.add(e.getMessage() + " · " + item);
                }
            }
            List<ResolvedRequest> resolved = new ArrayList<>(parsed.size());
            for (ParsedRequest entry : parsed) {
                Agency agency = entry.agencyCode() == null ? null : findAgency(entry.agencyCode());
                resolved.add(new ResolvedRequest(entry.request(), agency));
            }
            List<AgencyRequest> requests = new ArrayList<>(resolved.size());
            for (ResolvedRequest entry : resolved) {
                requests.add(attach(entry.request(), entry.agency()));
            }
            malformed.clear();
            malformed.addAll(skipped);
            return requests;
        } catch (RuntimeException e) {
            throw MockReplies.invalid("αιτημάτων πρακτορείων", e);      // και βλάβη του DAO: η ανάκτηση ξαναγίνεται
        }
    }

    private record ParsedRequest(AgencyRequest request, String agencyCode) {
    }

    private record ResolvedRequest(AgencyRequest request, Agency agency) {
    }

    private static AgencyRequest toRequest(Map<?, ?> item) {
        String requestId = MockReplies.text(item, "requestId");
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("αίτημα χωρίς requestId");
        }
        AgencyRequestType type = type(MockReplies.text(item, "type"));
        AgencyRequest request = new AgencyRequest(requestId, type, null,
                MockReplies.time(Objects.requireNonNull(MockReplies.text(item, "createdAt"), "createdAt")),
                AgencyRequestStatus.RECEIVED);
        request.setDetails(AgencyRequestPayload.read(type, item));     // ελλιπές περιεχόμενο → απόρριψη, όχι crash
        return request;
    }

    /**
     * Συνδέει το αίτημα με το πρακτορείο του. Ο κωδικός του Agency Service μπορεί να διαφέρει από τον δικό μας
     * κωδικό πρακτορείου, οπότε ψάχνουμε πρώτα με τον agencyServiceCode. Αν το πρακτορείο έχει ήδη αίτημα με το
     * ίδιο requestId (επικαλυπτόμενη ανάκτηση), επιστρέφεται εκείνο, ώστε να μη χαθεί η κατάστασή του.
     */
    private static AgencyRequest attach(AgencyRequest request, Agency agency) {
        if (agency == null) {
            return request;                 // άγνωστο ή χωρίς πρακτορείο: το απορρίπτει η αλυσίδα ελέγχων
        }
        for (AgencyRequest existing : agency.getRequests()) {
            if (existing.getRequestId().equals(request.getRequestId())) {
                return existing;
            }
        }
        agency.addRequest(request);
        return request;
    }

    private Agency findAgency(String serviceCode) {
        for (Agency agency : agencies.findAll()) {
            if (serviceCode.equals(agency.getAgencyServiceCode())) {
                return agency;
            }
        }
        return serviceCode.isBlank() ? null : agencies.findById(serviceCode).orElse(null);
    }

    /** Τα ονόματα του Agency Service αντιστοιχίζονται στο δικό μας enum. */
    private static AgencyRequestType type(String value) {
        if ("RESERVE".equals(value)) {
            return AgencyRequestType.BOOK;
        }
        if ("ISSUE".equals(value) || "CANCEL".equals(value) || "SETTLEMENT".equals(value)) {
            return AgencyRequestType.valueOf(value);
        }
        throw new IllegalArgumentException("άγνωστο είδος αιτήματος: " + value);
    }
}
