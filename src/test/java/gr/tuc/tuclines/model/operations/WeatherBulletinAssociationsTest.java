package gr.tuc.tuclines.model.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** F2.4: συσχετίσεις του {@link WeatherBulletin} με λιμάνι και δρομολόγια. */
class WeatherBulletinAssociationsTest {

    private static final LocalDateTime T = LocalDateTime.of(2027, 7, 6, 14, 0);

    private static WeatherBulletin bulletin() {
        return new WeatherBulletin("W1", "CHQ", T, WeatherBulletinKind.SAILING_BAN,
                T.plusHours(1), T.plusHours(5), null, null);
    }

    @Test
    void diagramFieldsAreAvailable() {
        WeatherBulletin b = bulletin();
        assertNull(b.getForecastSummary());
        b.setForecastSummary("strong wind");
        assertEquals("strong wind", b.getForecastSummary());
        assertTrue(b.isSailingBanActive(T.plusHours(2)));
        assertEquals(T.plusHours(1), b.getBanStart());
        assertEquals(T.plusHours(5), b.getBanEnd());
    }

    @Test
    void banIsActiveOnlyInsideItsValidityPeriod() {
        WeatherBulletin b = bulletin();                                  // ισχύει από T+1h έως T+5h
        assertFalse(b.isSailingBanActive(T));                            // πριν την έναρξη
        assertTrue(b.isSailingBanActive(T.plusHours(1)));                // ακριβώς στην έναρξη
        assertTrue(b.isSailingBanActive(T.plusHours(5)));                // ακριβώς στη λήξη
        assertFalse(b.isSailingBanActive(T.plusHours(6)));               // μετά τη λήξη
        WeatherBulletin wind = new WeatherBulletin("W2", "CHQ", T, WeatherBulletinKind.WIND_FORECAST,
                T.plusHours(1), T.plusHours(5), 7, null);
        assertFalse(wind.isSailingBanActive(T.plusHours(2)));            // πρόγνωση ανέμου: όχι απαγόρευση
    }

    @Test
    void portIgnoresABulletinOfAnotherPort() {
        Port chq = NetworkFixtures.port("CHQ");
        Port her = NetworkFixtures.port("HER");
        WeatherBulletin b = bulletin();                                  // δελτίο του CHQ
        chq.addWeatherBulletin(b);
        her.removeWeatherBulletin(b);                                    // λάθος λιμάνι: δεν αλλάζει τίποτα
        assertSame(chq, b.getPort());
        assertTrue(chq.getWeatherBulletins().contains(b));
        chq.removeWeatherBulletin(b);
        assertNull(b.getPort());
    }

    @Test
    void anEquivalentPortInstanceCanRemoveTheBulletin() {
        Port chq = NetworkFixtures.port("CHQ");
        Port sameChq = NetworkFixtures.port("CHQ");                      // άλλο αντικείμενο, ίδιος portCode
        WeatherBulletin b = bulletin();
        chq.addWeatherBulletin(b);
        sameChq.removeWeatherBulletin(b);
        assertNull(b.getPort());
    }

    @Test
    void portAssociationIsBidirectional() {
        WeatherBulletin b = bulletin();
        Port port = NetworkFixtures.port("CHQ");
        port.addWeatherBulletin(b);
        assertSame(port, b.getPort());
        assertTrue(port.getWeatherBulletins().contains(b));

        b.setPort(null);
        assertNull(b.getPort());
        assertTrue(port.getWeatherBulletins().isEmpty());
    }

    @Test
    void affectedTripsAreTracked() {
        WeatherBulletin b = bulletin();
        Route route = NetworkFixtures.bareRoute("R1", NetworkFixtures.ship("S1"));
        Trip trip = NetworkFixtures.trip(route, "T1", T);

        b.addAffectedTrip(trip);
        b.addAffectedTrip(trip);
        assertEquals(1, b.getAffectedTrips().size());
        assertTrue(b.getAffectedTrips().contains(trip));

        b.removeAffectedTrip(trip);
        assertTrue(b.getAffectedTrips().isEmpty());
    }
}
