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
 * <p>Περιορισμός: το {@code AgencyRequest} του μοντέλου δεν έχει πεδία για το περιεχόμενο του αιτήματος
 * (κατηγορίες, επιβάτες, ποσό). Όταν η αλυσίδα ελέγχων τα χρειαστεί, προστίθενται εκεί και διαβάζονται
 * στη μέθοδο {@code toRequest}.</p>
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
        Objects.requireNonNull(agencyCode, "agencyCode");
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

    /** Οι περιγραφές των κακοσχηματισμένων αιτημάτων από την τελευταία κλήση· η λίστα αδειάζει. */
    public synchronized List<String> takeMalformed() {
        List<String> taken = List.copyOf(malformed);
        malformed.clear();
        return taken;
    }

    private synchronized List<AgencyRequest> parse(String json) throws IntegrationException {
        try {
            List<?> items = MockReplies.list(MockReplies.object(json), "requests");
            List<AgencyRequest> requests = new ArrayList<>();
            List<String> skipped = new ArrayList<>();
            for (Object item : items) {
                try {
                    requests.add(toRequest((Map<?, ?>) item));
                } catch (RuntimeException e) {
                    skipped.add(e.getMessage() + " · " + item);
                }
            }
            malformed.addAll(skipped);         // μόνο αν η απάντηση ως όλο ήταν έγκυρη
            return requests;
        } catch (RuntimeException e) {
            throw MockReplies.invalid("αιτημάτων πρακτορείων", e);
        }
    }

    private AgencyRequest toRequest(Map<?, ?> item) {
        String requestId = MockReplies.text(item, "requestId");
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("αίτημα χωρίς requestId");
        }
        AgencyRequest request = new AgencyRequest(requestId, type(MockReplies.text(item, "type")), null,
                MockReplies.time(Objects.requireNonNull(MockReplies.text(item, "createdAt"), "createdAt")),
                AgencyRequestStatus.RECEIVED);
        String agencyCode = MockReplies.text(item, "agencyCode");
        if (agencyCode != null) {
            Agency agency = agencies.findById(agencyCode).orElse(null);
            if (agency != null) {
                agency.addRequest(request);
            }
        }
        return request;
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
