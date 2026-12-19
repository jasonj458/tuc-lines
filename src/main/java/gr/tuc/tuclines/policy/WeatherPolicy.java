package gr.tuc.tuclines.policy;

import java.util.List;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.operations.WeatherBulletin;

/**
 * Πολιτική καιρού (Strategy): αποφασίζει τι γίνεται με ένα δρομολόγιο όταν έρθει δελτίο.
 *
 * <p>Η εκφώνηση ζητά οι πολιτικές να αλλάζουν «χωρίς τροποποίηση του υπόλοιπου συστήματος»:
 * η υπηρεσία καιρού ξέρει μόνο αυτό το interface, οπότε νέα πολιτική = νέα κλάση.</p>
 */
public interface WeatherPolicy {

    /**
     * Η απόφαση για το δρομολόγιο· {@link WeatherDecision#none()} αν το δελτίο δεν το αφορά.
     *
     * @param superseded το δελτίο που αναθεωρεί το {@code bulletin}, αν έχει ήδη εφαρμοστεί· αλλιώς null
     */
    WeatherDecision decide(Trip trip, WeatherBulletin bulletin, WeatherBulletin superseded);

    /**
     * Απόφαση με τα υπόλοιπα απαγορευτικά που δεν έχουν αναθεωρηθεί.
     * Η λίστα δεν περιλαμβάνει το νέο δελτίο ή αυτό που αντικαθιστά.
     */
    default WeatherDecision decide(Trip trip, WeatherBulletin bulletin, WeatherBulletin superseded,
            List<WeatherBulletin> otherBans) {
        return decide(trip, bulletin, superseded);
    }
}
