package gr.tuc.tuclines.integration;

import java.util.Objects;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.ScenarioService;
import gr.tuc.tuclines.interfaces.WeatherService;

/**
 * Οι τρεις εξωτερικές υπηρεσίες του mock server, έτοιμες για την εφαρμογή.
 * Μόνο εδώ (πακέτο integration) δημιουργείται ο {@code MockServerClient} του μαθήματος.
 *
 * @param scenarios σενάρια προσομοίωσης
 * @param weather   δελτία καιρού (MeteoSub)
 * @param agencies  αιτήματα πρακτορείων, αποτελέσματα και δηλώσεις πωλήσεων
 */
public record MockServices(ScenarioService scenarios, WeatherService weather, AgencyGateway agencies) {

    /** Αναμονή απάντησης του server, σε δευτερόλεπτα. */
    public static final int TIMEOUT_SECONDS = 10;

    public MockServices {
        Objects.requireNonNull(scenarios, "scenarios");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(agencies, "agencies");
    }

    /**
     * Σύνδεση με τον mock server.
     *
     * @param url     π.χ. http://147.27.70.44:8000
     * @param apiKey  το κλειδί της ομάδας (δεν μπαίνει στο git)
     * @param agencyDAO τα πρακτορεία της εφαρμογής, για να αντιστοιχιστεί το agencyCode κάθε αιτήματος
     */
    public static MockServices connect(String url, String apiKey, AgencyDAO agencyDAO) {
        MockServerClient client = new MockServerClient(url, apiKey, TIMEOUT_SECONDS);
        return new MockServices(new MockScenarioAdapter(client), new MeteoSubWeatherAdapter(client),
                new MockAgencyAdapter(client, agencyDAO));
    }
}
