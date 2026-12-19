package gr.tuc.tuclines.integration.fake;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import gr.tuc.tuclines.integration.FetchWindow;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

/**
 * Fake {@link WeatherService} για tests χωρίς server.
 *
 * <p>Τα προεπιλεγμένα δελτία είναι μία απαγόρευση απόπλου και μία πρόγνωση ανέμου.
 * Μπορεί να αποτύχει σκόπιμα μέσω {@link #failWith(IntegrationException)}.</p>
 */
public final class FakeWeatherService implements WeatherService {

    private final List<WeatherBulletin> bulletins;
    private IntegrationException failure;

    private final Function<WeatherBulletin, LocalDateTime> timestamp;

    /** Τα προεπιλεγμένα δείγματα ανήκουν στην πρώτη ώρα του demo της 5/7/2027. */
    public FakeWeatherService() {
        this(defaultBulletins());
    }

    /** Κοινή ώρα δείγματος 00:30 της 5/7/2027. */
    public FakeWeatherService(List<WeatherBulletin> bulletins) {
        this(bulletins, item -> LocalDateTime.of(2027, 7, 5, 0, 30));
    }

    /** Τα tests δίνουν metadata χωρίς να προϋποθέτουν τα πεδία του F2. */
    public FakeWeatherService(List<WeatherBulletin> bulletins,
            Function<WeatherBulletin, LocalDateTime> timestamp) {
        this.bulletins = List.copyOf(bulletins);
        this.timestamp = Objects.requireNonNull(timestamp);
    }

    @Override
    public synchronized List<WeatherBulletin> fetchBulletins(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        if (failure != null) {
            throw failure;
        }
        FetchWindow window = new FetchWindow(fromExclusive, toInclusive);
        return bulletins.stream().filter(b -> window.contains(timestamp.apply(b))).toList();
    }

    /** Ορίζει την επόμενη αποτυχία· {@code null} σημαίνει επιτυχία. */
    public synchronized void failWith(IntegrationException failure) {
        this.failure = failure;
    }

    /** Επαναφέρει το fake σε κατάσταση επιτυχίας. */
    public synchronized void clearFailure() {
        this.failure = null;
    }

    private static List<WeatherBulletin> defaultBulletins() {
        return List.of(sample("W-1", WeatherBulletinKind.SAILING_BAN, null),
                sample("W-2", WeatherBulletinKind.WIND_FORECAST, 6));
    }

    /** Δείγμα δελτίου για το λιμάνι CHQ, εκδομένο 5/7/2027 00:30. */
    public static WeatherBulletin sample(String id, WeatherBulletinKind kind, Integer windBeaufort) {
        LocalDateTime issued = LocalDateTime.of(2027, 7, 5, 0, 30);
        return new WeatherBulletin(id, "CHQ", issued, kind, issued.plusHours(1), issued.plusHours(5),
                windBeaufort, null);
    }
}
