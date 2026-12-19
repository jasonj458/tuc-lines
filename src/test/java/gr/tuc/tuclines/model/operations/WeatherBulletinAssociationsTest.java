package gr.tuc.tuclines.model.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        assertTrue(b.isSailingBanActive());
        assertEquals(T.plusHours(1), b.getBanStart());
        assertEquals(T.plusHours(5), b.getBanEnd());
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
