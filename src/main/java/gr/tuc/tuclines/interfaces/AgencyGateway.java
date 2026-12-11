package gr.tuc.tuclines.interfaces;

import java.time.LocalDateTime;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequest;

/**
 * Πύλη προς το Agency Service: ανάκτηση αιτημάτων και αποστολή αποτελεσμάτων.
 *
 * <p>Κληρονομεί το write κομμάτι από το {@link SalesEventSender}, ώστε μία υλοποίηση
 * να εξυπηρετεί και το outbox. Τα αιτήματα ζητούνται πάντα σε παράθυρο
 * {@code (fromExclusive, toInclusive]} έως 336 ώρες.</p>
 */
public interface AgencyGateway extends SalesEventSender {

    /**
     * Αιτήματα όλων των πρακτορείων που δημιουργήθηκαν στο {@code (fromExclusive, toInclusive]}.
     *
     * @param fromExclusive αρχή παραθύρου, αποκλείεται
     * @param toInclusive   τέλος παραθύρου, περιλαμβάνεται
     * @return τα αιτήματα με τη σειρά άφιξης, ποτέ {@code null}
     * @throws IntegrationException αν η υπηρεσία δεν απάντησε ή έστειλε άκυρο payload
     */
    List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException;

    /**
     * Όπως {@link #fetchRequests(LocalDateTime, LocalDateTime)}, μόνο για ένα πρακτορείο.
     *
     * @param fromExclusive αρχή παραθύρου, αποκλείεται
     * @param toInclusive   τέλος παραθύρου, περιλαμβάνεται
     * @param agencyCode    ο κωδικός του πρακτορείου
     * @return τα αιτήματα του πρακτορείου, ποτέ {@code null}
     * @throws IntegrationException αν η υπηρεσία δεν απάντησε ή έστειλε άκυρο payload
     */
    List<AgencyRequest> fetchRequests(LocalDateTime fromExclusive, LocalDateTime toInclusive, String agencyCode)
            throws IntegrationException;
}
