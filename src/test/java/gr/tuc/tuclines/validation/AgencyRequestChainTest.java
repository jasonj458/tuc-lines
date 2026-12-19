package gr.tuc.tuclines.validation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.users.AgencyRequestType;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class AgencyRequestChainTest {

    private final RequestCheck chain = AgencyRequestChain.standard();

    /** Αίτημα που περνά όλους τους ελέγχους: 2 θέσεις από 10, 100 € με πίστωση 500 €. */
    private static RequestFacts valid(AgencyRequestType type) {
        return new RequestFacts(type, true, true, true, 2, 10, new BigDecimal("100"), new BigDecimal("500"));
    }

    @Test
    void validRequestsPassEveryCheck() {
        for (AgencyRequestType type : AgencyRequestType.values()) {
            assertTrue(chain.check(valid(type)).isEmpty(), type.name());
        }
    }

    @Test
    void unknownAgencyIsRejectedFirst() {
        // και το δρομολόγιο είναι άκυρο, όμως ο πρώτος κρίκος που απορρίπτει δίνει τον λόγο
        RequestFacts facts = new RequestFacts(AgencyRequestType.RESERVE, false, true, false, 2, 10, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(Optional.of("Άγνωστο πρακτορείο"), chain.check(facts));
    }

    @Test
    void closedTripIsRejected() {
        RequestFacts facts = new RequestFacts(AgencyRequestType.RESERVE, true, true, false, 2, 10, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(Optional.of("Το δρομολόγιο δεν είναι διαθέσιμο"), chain.check(facts));
    }

    @Test
    void notEnoughSeatsRejectsAReservation() {
        RequestFacts facts = new RequestFacts(AgencyRequestType.RESERVE, true, true, true, 11, 10, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(Optional.of("Δεν υπάρχουν αρκετές θέσεις"), chain.check(facts));
    }

    @Test
    void creditIsCheckedOnIssue() {
        RequestFacts facts = new RequestFacts(AgencyRequestType.ISSUE, true, true, true, 2, 10, new BigDecimal("600"), new BigDecimal("500"));
        assertEquals(Optional.of("Ξεπερνά το όριο πίστωσης"), chain.check(facts));
    }

    @Test
    void exactCreditLimitIsAccepted() {
        RequestFacts facts = new RequestFacts(AgencyRequestType.ISSUE, true, true, true, 2, 10, new BigDecimal("500"), new BigDecimal("500"));
        assertTrue(chain.check(facts).isEmpty());
    }

    @Test
    void settlementOnlyNeedsAnExistingAgency() {
        // καμία θέση, κλειστό δρομολόγιο, ποσό πάνω από την πίστωση: δεν αφορούν την εξόφληση
        RequestFacts facts = new RequestFacts(AgencyRequestType.SETTLEMENT, true, false, false, 0, 0, new BigDecimal("900"), BigDecimal.ZERO);
        assertTrue(chain.check(facts).isEmpty());
        RequestFacts unknown = new RequestFacts(AgencyRequestType.SETTLEMENT, false, false, false, 0, 0, BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(Optional.of("Άγνωστο πρακτορείο"), chain.check(unknown));
    }

    @Test
    void cancelDoesNotNeedSeatsCreditOrAnOpenTrip() {
        // δρομολόγιο που δεν δέχεται πωλήσεις: η ακύρωση επιτρέπεται (η Booking.cancel() ελέγχει το check-in)
        RequestFacts facts = new RequestFacts(AgencyRequestType.CANCEL, true, true, false, 50, 0, new BigDecimal("900"), BigDecimal.ZERO);
        assertTrue(chain.check(facts).isEmpty());
    }

    @Test
    void anotherAgencysBookingIsRejected() {
        RequestFacts issue = new RequestFacts(AgencyRequestType.ISSUE, true, false, true, 2, 10, BigDecimal.TEN, new BigDecimal("500"));
        RequestFacts cancel = new RequestFacts(AgencyRequestType.CANCEL, true, false, true, 2, 10, BigDecimal.TEN, new BigDecimal("500"));
        assertEquals(Optional.of("Η κράτηση δεν ανήκει στο πρακτορείο"), chain.check(issue));
        assertEquals(Optional.of("Η κράτηση δεν ανήκει στο πρακτορείο"), chain.check(cancel));
    }

    @Test
    void nonPositiveQuantitiesAreRejected() {
        RequestFacts noSeats = new RequestFacts(AgencyRequestType.RESERVE, true, true, true, 0, 10, BigDecimal.ZERO, BigDecimal.ZERO);
        RequestFacts noAmount = new RequestFacts(AgencyRequestType.ISSUE, true, true, true, 2, 10, BigDecimal.ZERO, new BigDecimal("500"));
        assertEquals(Optional.of("Μη έγκυρος αριθμός θέσεων"), chain.check(noSeats));
        assertEquals(Optional.of("Μη έγκυρο ποσό"), chain.check(noAmount));
    }

    @Test
    void anEmptyChainAcceptsEverything() {
        RequestCheck last = new CreditCheck();      // κρίκος χωρίς επόμενο: το τέλος της αλυσίδας
        assertTrue(last.check(valid(AgencyRequestType.RESERVE)).isEmpty());
    }
}
