package gr.tuc.tuclines.policy;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Set;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.WeatherBulletin;

/**
 * Η πολιτική καιρού της TUC Lines (Trip.puml, BR-050 έως BR-054).
 *
 * <ul>
 *   <li>Απαγόρευση απόπλου στην αρχική ώρα αναχώρησης: καθυστέρηση ως τη λήξη της αν η συνολική
 *       καθυστέρηση είναι έως 3 ώρες, αλλιώς ακύρωση (BR-052).</li>
 *   <li>Αναθεώρηση απαγόρευσης που δεν καλύπτει πια την αρχική ώρα: επιστροφή στην αρχική ώρα (BR-054).</li>
 *   <li>Πρόγνωση ανέμου στην ώρα αναχώρησης: μικρό πλοίο (Αράδαινα) από 7 μποφόρ ακυρώνεται,
 *       συμβατικό από 8 μποφόρ προειδοποιεί τους επιβάτες (BR-051).</li>
 * </ul>
 */
public class StandardWeatherPolicy implements WeatherPolicy {

    public static final int SMALL_SHIP_CANCEL_BEAUFORT = 7;
    public static final int WARNING_BEAUFORT = 8;

    private final Set<String> smallShipIds;     // πλοία με την ειδική πολιτική (π.χ. Αράδαινα)

    public StandardWeatherPolicy(Set<String> smallShipIds) {
        this.smallShipIds = Set.copyOf(Objects.requireNonNull(smallShipIds, "smallShipIds"));
    }

    @Override
    public WeatherDecision decide(Trip trip, WeatherBulletin bulletin) {
        if (!isBeforeDeparture(trip.getStatus())) {
            return WeatherDecision.none();          // ακυρωμένο ή ήδη αναχώρησε: η απόφαση δεν αλλάζει (BR-053)
        }
        return bulletin.isSailingBan() ? decideBan(trip, bulletin) : decideWind(trip, bulletin);
    }

    private WeatherDecision decideBan(Trip trip, WeatherBulletin ban) {
        LocalDateTime original = trip.getOriginalDepartureDateTime();
        boolean coversDeparture = !original.isBefore(ban.getBanStart()) && original.isBefore(ban.getBanEnd());
        if (!coversDeparture) {
            // Αναθεώρηση που δεν καλύπτει πια την αρχική ώρα: το καθυστερημένο δρομολόγιο επανέρχεται.
            boolean revision = ban.getSupersedes() != null && trip.getStatus() == TripStatus.DELAYED;
            return revision ? WeatherDecision.restore("Η απαγόρευση απόπλου άρθηκε.") : WeatherDecision.none();
        }
        if (ban.getBanEnd().equals(trip.getDepartureDateTime())) {
            return WeatherDecision.none();          // ίδιο δελτίο ξανά: έχει ήδη την ώρα λήξης της απαγόρευσης
        }
        Duration totalDelay = Duration.between(original, ban.getBanEnd());     // πάντα από την αρχική ώρα
        if (totalDelay.compareTo(Trip.MAX_DELAY) <= 0) {
            return WeatherDecision.delay(ban.getBanEnd(), "Απαγόρευση απόπλου");
        }
        return WeatherDecision.cancel("Απαγόρευση απόπλου πάνω από 3 ώρες");
    }

    private WeatherDecision decideWind(Trip trip, WeatherBulletin forecast) {
        LocalDateTime departure = trip.getDepartureDateTime();
        boolean coversDeparture = !departure.isBefore(forecast.getValidFrom())
                && !departure.isAfter(forecast.getValidTo());
        if (!coversDeparture) {
            return WeatherDecision.none();
        }
        int wind = forecast.getWindBeaufort();
        if (smallShipIds.contains(trip.getShip().getShipId())) {
            return wind >= SMALL_SHIP_CANCEL_BEAUFORT
                    ? WeatherDecision.cancel("Άνεμος " + wind + " μποφόρ για μικρό πλοίο")
                    : WeatherDecision.none();
        }
        return wind >= WARNING_BEAUFORT
                ? WeatherDecision.warn("Πιθανή διαταραχή λόγω καιρού (" + wind + " μποφόρ).")
                : WeatherDecision.none();
    }

    private static boolean isBeforeDeparture(TripStatus status) {
        return status == TripStatus.SCHEDULED || status == TripStatus.CHECK_IN_OPEN
                || status == TripStatus.CHECK_IN_CLOSED || status == TripStatus.DELAYED;
    }
}
