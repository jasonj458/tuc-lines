package gr.tuc.tuclines.integration.fake;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import gr.tuc.tuclines.integration.FetchWindow;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.model.users.AgencyRequest;

/**
 * Fake {@link AgencyGateway} για tests χωρίς server.
 *
 * <p>Επιστρέφει σταθερά αιτήματα και κληρονομεί την καταγραφή των
 * {@code postResults}/{@code postSalesEvents} από το {@link FakeSalesEventSender}.
 * Τα πεδία metadata των αιτημάτων μπορούν να δοθούν από τα tests μέσω των
 * {@code Function} παραμέτρων· τα προεπιλεγμένα δείγματα έχουν το κοινό αίτημα AG-1.</p>
 */
public final class FakeAgencyGateway extends FakeSalesEventSender implements AgencyGateway {

    private final List<AgencyRequest> requests;

    private final Function<AgencyRequest, LocalDateTime> timestamp;
    private final Function<AgencyRequest, String> agency;

    /** Τα προεπιλεγμένα δείγματα ανήκουν στην πρώτη ώρα του demo της 5/7/2027. */
    public FakeAgencyGateway() {
        this(defaultRequests());
    }

    /** Κοινή ώρα δείγματος 00:30 και πρακτορείο AG-1 όπου εφαρμόζεται. */
    public FakeAgencyGateway(List<AgencyRequest> requests) {
        this(requests, item -> LocalDateTime.of(2027, 7, 5, 0, 30), item -> "AG-1");
    }

    /** Τα tests δίνουν metadata χωρίς να προϋποθέτουν τα πεδία του F2. */
    public FakeAgencyGateway(List<AgencyRequest> requests,
            Function<AgencyRequest, LocalDateTime> timestamp, Function<AgencyRequest, String> agency) {
        this.requests = List.copyOf(requests);
        this.timestamp = Objects.requireNonNull(timestamp);
        this.agency = Objects.requireNonNull(agency);
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        checkFailure();
        FetchWindow window = new FetchWindow(fromExclusive, toInclusive);
        return requests.stream().filter(r -> window.contains(timestamp.apply(r))).toList();
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive,
            String agencyCode) throws IntegrationException {
        if (agencyCode == null || agencyCode.isBlank()) {
            throw new IllegalArgumentException("Missing agency code");
        }
        return fetchRequests(fromExclusive, toInclusive).stream()
                .filter(r -> agencyCode.equals(agency.apply(r))).toList();
    }

    private static List<AgencyRequest> defaultRequests() {
        return List.of(request("Q1"), request("Q2"));
    }

    private static AgencyRequest request(String id) {
        return new AgencyRequest(id, null, null, null, null);
    }
}
