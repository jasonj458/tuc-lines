package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Tests του {@link MeteoSubWeatherAdapter} χωρίς server: ο client αντικαθίσταται από
 * υποκλάση που επιστρέφει έτοιμο κείμενο ή πετά εξαίρεση.
 */
class MeteoSubWeatherAdapterTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2027, 7, 6, 13, 0);
    private static final LocalDateTime TO = LocalDateTime.of(2027, 7, 6, 14, 0);

    /** Το παράδειγμα του οδηγού (§4.1) με ένα δελτίο ανέμου επιπλέον. */
    private static final String DEMO_JSON = """
            {"provider": "MeteoSub Pro", "query_from": "2027-07-06T13:00:00", "query_to": "2027-07-06T14:00:00",
             "bulletins": [
               {"bulletin_id": "DEMO-W01", "port_code": "CHQ", "issued_at": "2027-07-06T14:00:00",
                "kind": "DEPARTURE_BAN", "valid_from": "2027-07-06T19:00:00", "valid_to": "2027-07-06T23:00:00",
                "wind_bft": null, "supersedes": null},
               {"bulletin_id": "DEMO-W02", "port_code": "PIR", "issued_at": "2027-07-06T13:30:00",
                "kind": "WIND_FORECAST", "valid_from": "2027-07-06T18:00:00", "valid_to": "2027-07-07T06:00:00",
                "wind_bft": 7, "supersedes": "DEMO-W00"}
             ]}
            """;

    /** Ψεύτικος client: δεν ανοίγει σύνδεση, θυμάται τα ορίσματα της τελευταίας κλήσης. */
    private static class StubClient extends MockServerClient {
        private final String body;
        private final MockServerException error;
        String lastFrom;
        String lastTo;

        StubClient(String body, MockServerException error) {
            super("http://localhost", "test-key", 1);
            this.body = body;
            this.error = error;
        }

        @Override
        public String getMeteoBulletins(String fromIso, String toIso) throws MockServerException {
            lastFrom = fromIso;
            lastTo = toIso;
            if (error != null) {
                throw error;
            }
            return body;
        }
    }

    @Test
    void convertsJsonToBulletins() throws IntegrationException {
        StubClient client = new StubClient(DEMO_JSON, null);
        List<WeatherBulletin> bulletins = new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, TO);

        // Ο server παίρνει χρόνους με δευτερόλεπτα.
        assertEquals("2027-07-06T13:00:00", client.lastFrom);
        assertEquals("2027-07-06T14:00:00", client.lastTo);

        assertEquals(2, bulletins.size());
        WeatherBulletin ban = bulletins.get(0);
        assertEquals("DEMO-W01", ban.getBulletinId());
        assertEquals("CHQ", ban.getPortCode());
        assertEquals(WeatherBulletinKind.SAILING_BAN, ban.getKind());
        assertTrue(ban.isSailingBan());
        assertEquals(LocalDateTime.of(2027, 7, 6, 19, 0), ban.getValidFrom());
        assertNull(ban.getWindBeaufort());
        assertNull(ban.getSupersedes());

        WeatherBulletin wind = bulletins.get(1);
        assertEquals(WeatherBulletinKind.WIND_FORECAST, wind.getKind());
        assertEquals(7, wind.getWindBeaufort());
        assertEquals("DEMO-W00", wind.getSupersedes());
    }

    @Test
    void serverErrorIsTransient() {
        StubClient client = new StubClient(null, new MockServerException(503, null, "unavailable"));
        IntegrationException e = assertThrows(IntegrationException.class,
                () -> new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, TO));
        assertTrue(e.isTransient());
    }

    @Test
    void badRequestIsNotTransient() {
        StubClient client = new StubClient(null, new MockServerException(422, "{}", "invalid"));
        IntegrationException e = assertThrows(IntegrationException.class,
                () -> new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, TO));
        assertFalse(e.isTransient());
    }

    @Test
    void truncatedJsonIsTransient() {
        StubClient client = new StubClient(DEMO_JSON.substring(0, 120), null);
        IntegrationException e = assertThrows(IntegrationException.class,
                () -> new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, TO));
        assertTrue(e.isTransient());
    }

    @Test
    void wrongStructureIsRejected() {
        // Λείπει ο πίνακας "bulletins", άγνωστο kind, άνεμος εκτός 0-12 ή εκτός int.
        String noList = "{\"provider\": \"MeteoSub Pro\"}";
        String badKind = DEMO_JSON.replace("DEPARTURE_BAN", "STORM");
        String windTooHigh = DEMO_JSON.replace("\"wind_bft\": 7", "\"wind_bft\": 13");
        String windOverflow = DEMO_JSON.replace("\"wind_bft\": 7", "\"wind_bft\": 4294967303");
        for (String body : List.of(noList, badKind, windTooHigh, windOverflow)) {
            StubClient client = new StubClient(body, null);
            assertThrows(IntegrationException.class,
                    () -> new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, TO));
        }
    }

    @Test
    void windowOver336HoursIsRefusedBeforeCall() {
        StubClient client = new StubClient(DEMO_JSON, null);
        assertThrows(IllegalArgumentException.class,
                () -> new MeteoSubWeatherAdapter(client).fetchBulletins(FROM, FROM.plusDays(15)));
        assertNull(client.lastFrom);
    }
}
