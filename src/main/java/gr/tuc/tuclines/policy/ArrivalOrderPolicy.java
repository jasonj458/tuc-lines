package gr.tuc.tuclines.policy;

import java.util.Comparator;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequest;

/**
 * Σειρά άφιξης (κανόνας 17, η αρχική πολιτική): πρώτα όποιο αίτημα δημιουργήθηκε νωρίτερα.
 * Αίτημα χωρίς ώρα πάει στο τέλος (θα απορριφθεί ή θα εκτελεστεί τελευταίο, χωρίς να σταματήσει η παρτίδα).
 */
public class ArrivalOrderPolicy implements RequestPriorityPolicy {

    @Override
    public List<AgencyRequest> order(List<AgencyRequest> requests) {
        return requests.stream()
                .sorted(Comparator.comparing(AgencyRequest::getReceivedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(AgencyRequest::getRequestId))      // ίδια ώρα: σταθερή σειρά
                .toList();
    }
}
