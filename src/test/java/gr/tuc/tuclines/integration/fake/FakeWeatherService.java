package gr.tuc.tuclines.integration.fake;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.operations.WeatherBulletin;

/**
 * Fake {@link WeatherService} για tests χωρίς server.
 *
 * <p>Μέχρι να συμπληρωθούν τα πεδία του {@link WeatherBulletin} (F2.4), τα
 * προεπιλεγμένα δελτία είναι δύο σταθερές κενές οντότητες. Μπορεί να αποτύχει
 * σκόπιμα μέσω {@link #failWith(IntegrationException)}.</p>
 */
public final class FakeWeatherService implements WeatherService {

    private final List<WeatherBulletin> bulletins;
    private IntegrationException failure;

    /** Δύο σταθερά, κενά δελτία. */
    public FakeWeatherService() {
        this(defaultBulletins());
    }

    /**
     * @param bulletins τα δελτία που θα επιστρέφονται
     */
    public FakeWeatherService(List<WeatherBulletin> bulletins) {
        this.bulletins = List.copyOf(Objects.requireNonNull(bulletins, "bulletins"));
    }

    @Override
    public List<WeatherBulletin> fetchBulletins(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        if (failure != null) {
            throw failure;
        }
        return bulletins;
    }

    /** Ορίζει την επόμενη αποτυχία· {@code null} σημαίνει επιτυχία. */
    public void failWith(IntegrationException failure) {
        this.failure = failure;
    }

    /** Επαναφέρει το fake σε κατάσταση επιτυχίας. */
    public void clearFailure() {
        this.failure = null;
    }

    private static List<WeatherBulletin> defaultBulletins() {
        return List.of(new WeatherBulletin(), new WeatherBulletin());
    }
}
