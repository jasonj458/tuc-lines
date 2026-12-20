package gr.tuc.tuclines.policy;

import java.util.ArrayList;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestType;

/**
 * Πρώτα οι εξοφλήσεις (αυξάνουν την πίστωση), μετά όλα τα άλλα με σειρά άφιξης.
 * Έτσι μια έκδοση δεν απορρίπτεται για πίστωση που θα κάλυπτε η εξόφληση της ίδιας ώρας, ενώ
 * RESERVE, ISSUE και CANCEL της ίδιας κράτησης εκτελούνται με τη σειρά που στάλθηκαν.
 */
public class SettlementsFirstPolicy implements RequestPriorityPolicy {

    @Override
    public List<AgencyRequest> order(List<AgencyRequest> requests) {
        List<AgencyRequest> settlements = new ArrayList<>();
        List<AgencyRequest> others = new ArrayList<>();
        for (AgencyRequest request : new ArrivalOrderPolicy().order(requests)) {
            if (request.getRequestType() == AgencyRequestType.SETTLEMENT) {
                settlements.add(request);
            } else {
                others.add(request);
            }
        }
        settlements.addAll(others);
        return settlements;
    }
}
