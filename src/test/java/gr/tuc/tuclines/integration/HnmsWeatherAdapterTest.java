package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

class HnmsWeatherAdapterTest {
    private static final LocalDateTime FROM = LocalDateTime.of(2027, 7, 6, 13, 0);
    private static final LocalDateTime TO = FROM.plusHours(1);

    @Test
    void convertsSailingBanAndWindForecastFromTheHnmsFormat() throws IntegrationException {
        var bulletins = adapter("""
                <deltia>
                  <deltio kodikos="W01" limani="CHQ" ekdosi="06/07/2027 14:00" eidos="APAGOREYSI_APOPLOY"
                      isxys_apo="06/07/2027 19:00" isxys_eos="06/07/2027 23:00" mpofor="" antikathista=""/>
                  <deltio kodikos="W02" limani="PIR" ekdosi="06/07/2027 14:00" eidos="PROGNOSI_ANEMOY"
                      isxys_apo="06/07/2027 19:00" isxys_eos="06/07/2027 23:00" mpofor="8" antikathista="W00"/>
                </deltia>
                """).fetchBulletins(FROM, TO);

        assertEquals(2, bulletins.size());
        assertTrue(bulletins.get(0).isSailingBan());
        assertNull(bulletins.get(0).getWindBeaufort());
        assertEquals("CHQ", bulletins.get(0).getPortCode());
        assertEquals(TO, bulletins.get(0).getIssuedAt());
        assertEquals(WeatherBulletinKind.WIND_FORECAST, bulletins.get(1).getKind());
        assertEquals(8, bulletins.get(1).getWindBeaufort());
        assertEquals("W00", bulletins.get(1).getSupersedes());
    }

    @Test
    void invalidResponseIsAnIntegrationFailure() {
        var failure = assertThrows(IntegrationException.class,
                () -> adapter("<error/>").fetchBulletins(FROM, TO));
        assertTrue(failure.isTransient());
        assertThrows(IntegrationException.class,
                () -> adapter("<!DOCTYPE deltia SYSTEM \"file:///etc/passwd\"><deltia/>").fetchBulletins(FROM, TO));
        assertThrows(IntegrationException.class,
                () -> adapter("<deltia>corrupted</deltia>").fetchBulletins(FROM, TO));
    }

    private static HnmsWeatherAdapter adapter(String response) {
        return new HnmsWeatherAdapter(new MockServerClient("http://localhost", "test-key", 1) {
            @Override
            public String getHnmsDeltia(String from, String to) {
                assertEquals("06/07/2027 13:00", from);
                assertEquals("06/07/2027 14:00", to);
                return response;
            }
        });
    }
}
