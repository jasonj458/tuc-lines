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
 *   <li>Απαγόρευση απόπλου στο λιμάνι αναχώρησης την ώρα που θα φύγει το πλοίο: καθυστέρηση ως τη
 *       λήξη της, αν η συνολική καθυστέρηση από την αρχική ώρα είναι έως 3 ώρες, αλλιώς ακύρωση (BR-052).
 *       Η λήξη είναι η πρώτη επιτρεπτή ώρα αναχώρησης.</li>
 *   <li>Αναθεώρηση της απαγόρευσης που καθυστέρησε το δρομολόγιο: νέος υπολογισμός από την αρχική
 *       ώρα, νωρίτερα ή αργότερα, ή επιστροφή στην αρχική ώρα αν δεν την καλύπτει πια (BR-054).</li>
 *   <li>Πρόγνωση ανέμου στο λιμάνι αναχώρησης (ώρα αναχώρησης) ή άφιξης (ώρα άφιξης): μικρό πλοίο
 *       (Αράδαινα) από 7 μποφόρ ακυρώνεται, συμβατικό από 8 μποφόρ προειδοποιεί (BR-051).</li>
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
    public WeatherDecision decide(Trip trip, WeatherBulletin bulletin, WeatherBulletin superseded) {
        if (!isBeforeDeparture(trip.getStatus())) {
            return WeatherDecision.none();          // ακυρωμένο ή ήδη αναχώρησε: η απόφαση δεν αλλάζει (BR-053)
        }
        return bulletin.isSailingBan() ? decideBan(trip, bulletin, superseded) : decideWind(trip, bulletin);
    }

    private WeatherDecision decideBan(Trip trip, WeatherBulletin ban, WeatherBulletin superseded) {
        if (!ban.getPortCode().equals(departurePort(trip))) {
            return WeatherDecision.none();          // η απαγόρευση απόπλου αφορά μόνο το λιμάνι αναχώρησης
        }
        // Αναθεώρηση του δελτίου που καθυστέρησε αυτό το δρομολόγιο: μετράμε ξανά από την αρχική ώρα.
        boolean revision = superseded != null && superseded.getAffectedTrips().contains(trip)
                && trip.getStatus() == TripStatus.DELAYED;
        LocalDateTime checked = revision ? trip.getOriginalDepartureDateTime() : trip.getDepartureDateTime();
        boolean covers = !checked.isBefore(ban.getBanStart()) && checked.isBefore(ban.getBanEnd());
        if (!covers) {
            return revision ? WeatherDecision.restore("Η απαγόρευση απόπλου άρθηκε.") : WeatherDecision.none();
        }
        if (ban.getBanEnd().equals(trip.getDepartureDateTime())) {
            return WeatherDecision.none();          // έχει ήδη αυτή την ώρα αναχώρησης
        }
        Duration totalDelay = Duration.between(trip.getOriginalDepartureDateTime(), ban.getBanEnd());
        if (totalDelay.compareTo(Trip.MAX_DELAY) <= 0) {
            return WeatherDecision.delay(ban.getBanEnd(), "Απαγόρευση απόπλου");
        }
        return WeatherDecision.cancel("Απαγόρευση απόπλου πάνω από 3 ώρες");
    }

    private WeatherDecision decideWind(Trip trip, WeatherBulletin forecast) {
        // Η πρόγνωση μετρά στην ώρα που το πλοίο βρίσκεται σε αυτό το λιμάνι.
        LocalDateTime time;
        if (forecast.getPortCode().equals(departurePort(trip))) {
            time = trip.getDepartureDateTime();
        } else if (forecast.getPortCode().equals(trip.getRoute().getArrivalPort().getPortCode())) {
            time = trip.getArrivalDateTime();
        } else {
            return WeatherDecision.none();
        }
        if (time.isBefore(forecast.getValidFrom()) || time.isAfter(forecast.getValidTo())) {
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

    private static String departurePort(Trip trip) {
        return trip.getRoute().getDeparturePort().getPortCode();
    }

    private static boolean isBeforeDeparture(TripStatus status) {
        return status == TripStatus.SCHEDULED || status == TripStatus.CHECK_IN_OPEN
                || status == TripStatus.CHECK_IN_CLOSED || status == TripStatus.DELAYED;
    }
}
