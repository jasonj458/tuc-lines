package gr.tuc.tuclines.interfaces;

import java.time.LocalDate;
import java.util.List;

/** UC-07. Ο controller ζητά κωδικούς δρομολογίων πριν ελέγξει διαθεσιμότητα. */
public interface TripSearchService {
    /** Επιστρέφει τους κωδικούς με τη σειρά αναχώρησης, ή κενή λίστα. */
    List<String> findTripCodes(String originPort, String destinationPort, LocalDate departureDate);
}
