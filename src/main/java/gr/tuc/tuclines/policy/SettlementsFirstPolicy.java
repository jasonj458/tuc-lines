package gr.tuc.tuclines.policy;

import java.util.Comparator;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestType;

/**
 * Πρώτα όσα απελευθερώνουν πόρους, μετά όσα τους δεσμεύουν: εξοφλήσεις (αυξάνουν την πίστωση),
 * ακυρώσεις (ελευθερώνουν θέσεις), εκδόσεις, και τέλος νέες δεσμεύσεις. Μέσα σε κάθε είδος, σειρά άφιξης.
 * Έτσι μια έκδοση δεν απορρίπτεται για πίστωση που θα κάλυπτε η εξόφληση της ίδιας ώρας.
 */
public class SettlementsFirstPolicy implements RequestPriorityPolicy {

    private static final List<AgencyRequestType> ORDER = List.of(AgencyRequestType.SETTLEMENT,
            AgencyRequestType.CANCEL, AgencyRequestType.ISSUE, AgencyRequestType.BOOK);

    @Override
    public List<AgencyRequest> order(List<AgencyRequest> requests) {
        return new ArrivalOrderPolicy().order(requests).stream()
                .sorted(Comparator.comparingInt(request -> ORDER.indexOf(request.getRequestType())))
                .toList();      // η ταξινόμηση είναι σταθερή: κρατά τη σειρά άφιξης μέσα σε κάθε είδος
    }
}
