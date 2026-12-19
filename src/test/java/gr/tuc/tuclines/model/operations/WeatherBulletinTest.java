package gr.tuc.tuclines.model.operations;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** Οι κανόνες του constructor του {@link WeatherBulletin}. */
class WeatherBulletinTest {

    private static final LocalDateTime T = LocalDateTime.of(2027, 7, 6, 14, 0);

    private static WeatherBulletin bulletin(WeatherBulletinKind kind, LocalDateTime to, Integer wind) {
        return new WeatherBulletin("W1", "CHQ", T, kind, T.plusHours(5), to, wind, null);
    }

    @Test
    void acceptsValidBanAndForecast() {
        assertDoesNotThrow(() -> bulletin(WeatherBulletinKind.SAILING_BAN, T.plusHours(9), null));
        assertDoesNotThrow(() -> bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), 0));
        assertDoesNotThrow(() -> bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), 12));
    }

    @Test
    void rejectsReversedValidity() {
        assertThrows(IllegalArgumentException.class,
                () -> bulletin(WeatherBulletinKind.SAILING_BAN, T.plusHours(1), null));
    }

    @Test
    void windMustMatchKind() {
        assertThrows(IllegalArgumentException.class,
                () -> bulletin(WeatherBulletinKind.SAILING_BAN, T.plusHours(9), 8));
        assertThrows(IllegalArgumentException.class,
                () -> bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), null));
        assertThrows(IllegalArgumentException.class,
                () -> bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), 13));
        assertThrows(IllegalArgumentException.class,
                () -> bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), -1));
    }

    @Test
    void equalityUsesId() {
        WeatherBulletin a = bulletin(WeatherBulletinKind.SAILING_BAN, T.plusHours(9), null);
        WeatherBulletin b = bulletin(WeatherBulletinKind.WIND_FORECAST, T.plusHours(9), 5);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }
}
