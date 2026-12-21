package gr.tuc.tuclines.policy;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;

/**
 * Η πολιτική καιρού της TUC Lines (Trip.puml, BR-050 έως BR-054).
 *
 * <ul>
 *   <li>Απαγόρευση απόπλου στο λιμάνι αναχώρησης την ώρα που θα φύγει το πλοίο: καθυστέρηση ως τη
 *       λήξη της, αν η συνολική καθυστέρηση από την αρχική ώρα είναι έως 3 ώρες, αλλιώς ακύρωση (BR-052).
 *       Στη λήξη επιτρέπεται η αναχώρηση αν δεν ισχύει άλλο απαγορευτικό.</li>
 *   <li>Αναθεώρηση απαγόρευσης για καθυστερημένο δρομολόγιο: επανυπολογισμός από την αρχική
 *       ώρα με τα απαγορευτικά που εξακολουθούν να ισχύουν (BR-054).</li>
 *   <li>Πρόγνωση ανέμου στο λιμάνι αναχώρησης (ώρα αναχώρησης) ή άφιξης (ώρα άφιξης): μικρό πλοίο
 *       (Αράδαινα) από 7 μποφόρ ακυρώνεται, συμβατικό από 8 μποφόρ προειδοποιεί (BR-051).</li>
 * </ul>
 */
public class StandardWeatherPolicy implements WeatherPolicy {

    public static final int SMALL_SHIP_CANCEL_BEAUFORT = 7;
    public static final int WARNING_BEAUFORT = 8;

    private final Set<String> smallShipIds;     // πλοία με την ειδική πολιτική (π.χ. Αράδαινα)
    private final SystemConfig config;          // null: προεπιλογή 3 ωρών (BR-025)

    public StandardWeatherPolicy(Set<String> smallShipIds) {
        this(smallShipIds, null);
    }

    public StandardWeatherPolicy(Set<String> smallShipIds, SystemConfig config) {
        this.smallShipIds = Set.copyOf(Objects.requireNonNull(smallShipIds, "smallShipIds"));
        this.config = config;
    }

    private Duration maxDelay() {
        return config == null ? Trip.MAX_DELAY : Duration.ofHours(config.getWeatherCancelDelayHours());
    }

    @Override
    public WeatherDecision decide(Trip trip, WeatherBulletin bulletin, WeatherBulletin superseded) {
        return decide(trip, bulletin, superseded, List.of());
    }

    @Override
    public WeatherDecision decide(Trip trip, WeatherBulletin bulletin, WeatherBulletin superseded,
            List<WeatherBulletin> otherBans) {
        if (!isBeforeDeparture(trip.getStatus())) {
            return WeatherDecision.none();          // ακυρωμένο ή ήδη αναχώρησε (BR-053)
        }
        return bulletin.isSailingBan() ? decideBan(trip, bulletin, superseded, otherBans)
                : decideWind(trip, bulletin);
    }

    private WeatherDecision decideBan(Trip trip, WeatherBulletin ban, WeatherBulletin superseded,
            List<WeatherBulletin> otherBans) {
        String port = departurePort(trip);
        if (!ban.getPortCode().equals(port)) {
            return WeatherDecision.none();
        }
        var bans = new ArrayList<WeatherBulletin>();
        for (WeatherBulletin other : otherBans) {
            if (other.getPortCode().equals(port)) {
                bans.add(other);
            }
        }

        LocalDateTime original = trip.getOriginalDepartureDateTime();
        LocalDateTime current = trip.getDepartureDateTime();
        LocalDateTime earliest = current;
        if (trip.getStatus() == TripStatus.DELAYED && superseded != null
                && superseded.isSailingBan() && superseded.getPortCode().equals(port)) {
            // Αναθεώρηση μπορεί να φέρει την αναχώρηση νωρίτερα μόνο αν τα προηγούμενα
            // απαγορευτικά εξηγούν την τρέχουσα καθυστέρηση.
            bans.add(superseded);
            if (firstAllowedDeparture(original, bans).equals(current)) {
                earliest = original;
            }
            bans.remove(bans.size() - 1);
        }

        bans.add(ban);
        LocalDateTime next = firstAllowedDeparture(earliest, bans);
        if (next.equals(current)) {
            return WeatherDecision.none();
        }
        if (next.equals(original)) {
            return WeatherDecision.restore("Η απαγόρευση απόπλου άρθηκε.");
        }
        Duration limit = maxDelay();
        if (Duration.between(original, next).compareTo(limit) <= 0) {
            return WeatherDecision.delay(next, "Απαγόρευση απόπλου");
        }
        return WeatherDecision.cancel("Απαγόρευση απόπλου πάνω από " + limit.toHours() + " ώρες");
    }

    private static LocalDateTime firstAllowedDeparture(LocalDateTime start, List<WeatherBulletin> bans) {
        LocalDateTime departure = start;
        for (WeatherBulletin ban : bans.stream().sorted(Comparator.comparing(WeatherBulletin::getBanStart)).toList()) {
            if (ban.getBanStart().isAfter(departure)) {
                break;
            }
            // Η λήξη επιτρέπεται. Απαγορευτικό που ξεκινά ακριβώς εκεί παρατείνει την καθυστέρηση.
            if (ban.getBanEnd().isAfter(departure)) {
                departure = ban.getBanEnd();
            }
        }
        return departure;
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
