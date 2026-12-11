package gr.tuc.tuclines.interfaces;

import java.time.LocalDateTime;
import java.util.List;

import gr.tuc.tuclines.model.operations.WeatherBulletin;

/**
 * Πρόσβαση στα δελτία καιρού (MeteoSub ή ΕΜΥ) με εσωτερικούς τύπους του μοντέλου.
 *
 * <p>Ο Adapter του {@code integration} παίρνει JSON/XML από τον mock server και
 * επιστρέφει {@link WeatherBulletin}. Καμία άλλη κλάση δεν βλέπει το jar.</p>
 */
public interface WeatherService {

    /**
     * Δελτία που εκδόθηκαν στο διάστημα {@code (fromExclusive, toInclusive]}.
     *
     * @param fromExclusive αρχή παραθύρου, αποκλείεται
     * @param toInclusive   τέλος παραθύρου, περιλαμβάνεται
     * @return τα δελτία με τη σειρά του παρόχου, ποτέ {@code null}
     * @throws IntegrationException αν η υπηρεσία δεν απάντησε ή έστειλε άκυρο payload
     */
    List<WeatherBulletin> fetchBulletins(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException;
}
