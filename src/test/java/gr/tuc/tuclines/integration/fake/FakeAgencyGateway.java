package gr.tuc.tuclines.integration.fake;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.model.users.AgencyRequest;

/**
 * Fake {@link AgencyGateway} για tests χωρίς server.
 *
 * <p>Επιστρέφει σταθερά αιτήματα και κληρονομεί την καταγραφή των
 * {@code postResults}/{@code postSalesEvents} από το {@link FakeSalesEventSender}.
 * Μέχρι να συμπληρωθούν τα πεδία του {@link AgencyRequest} (F2.2), τα προεπιλεγμένα
 * αιτήματα είναι δύο κενές οντότητες.</p>
 */
public final class FakeAgencyGateway extends FakeSalesEventSender implements AgencyGateway {

    private final List<AgencyRequest> requests;

    /** Δύο σταθερά, κενά αιτήματα. */
    public FakeAgencyGateway() {
        this(defaultRequests());
    }

    /**
     * @param requests τα αιτήματα που θα επιστρέφονται
     */
    public FakeAgencyGateway(List<AgencyRequest> requests) {
        this.requests = List.copyOf(Objects.requireNonNull(requests, "requests"));
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        checkFailure();
        return requests;
    }

    @Override
    public List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive,
            String agencyCode) throws IntegrationException {
        checkFailure();
        // Χωρίς πεδία στο AgencyRequest (F2.2) δεν μπορούμε να φιλτράρουμε· επιστρέφουμε το ίδιο σύνολο.
        return requests;
    }

    private static List<AgencyRequest> defaultRequests() {
        return List.of(new AgencyRequest(), new AgencyRequest());
    }
}
