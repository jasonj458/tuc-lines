package gr.tuc.tuclines.integration;

import java.util.Objects;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.ScenarioService;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.operations.WeatherProvider;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Οι εξωτερικές υπηρεσίες του mock server, έτοιμες για την εφαρμογή.
 * Μόνο εδώ (πακέτο integration) δημιουργείται ο {@code MockServerClient} του μαθήματος.
 *
 * @param scenarios σενάρια προσομοίωσης
 * @param weather   δελτία καιρού (MeteoSub ή ΕΜΥ)
 * @param agencies  αιτήματα πρακτορείων, αποτελέσματα και δηλώσεις πωλήσεων
 * @param payments  χρεώσεις και επιστροφές, ή null για σύνθεση δοκιμών
 */
public record MockServices(ScenarioService scenarios, WeatherService weather, AgencyGateway agencies,
        PaymentService payments) {

    /** Αναμονή απάντησης του server, σε δευτερόλεπτα. */
    public static final int TIMEOUT_SECONDS = 10;

    public MockServices {
        Objects.requireNonNull(scenarios, "scenarios");
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(agencies, "agencies");
    }

    public MockServices(ScenarioService scenarios, WeatherService weather, AgencyGateway agencies) {
        this(scenarios, weather, agencies, null);
    }

    /**
     * Σύνδεση με τον mock server.
     *
     * @param url     π.χ. http://147.27.70.44:8000
     * @param apiKey  το κλειδί της ομάδας (δεν μπαίνει στο git)
     * @param agencyDAO τα πρακτορεία της εφαρμογής, για να αντιστοιχιστεί το agencyCode κάθε αιτήματος
     */
    public static MockServices connect(String url, String apiKey, AgencyDAO agencyDAO) {
        return connect(url, apiKey, agencyDAO, WeatherProvider.METEOSUB);
    }

    public static MockServices connect(String url, String apiKey, AgencyDAO agencyDAO, WeatherProvider provider) {
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(apiKey, "apiKey");
        Objects.requireNonNull(agencyDAO, "agencyDAO");
        Objects.requireNonNull(provider, "provider");
        MockServerClient client = new MockServerClient(url, apiKey, TIMEOUT_SECONDS);
        WeatherService weather = switch (provider) {
            case METEOSUB -> new MeteoSubWeatherAdapter(client);
            case HNMS -> new HnmsWeatherAdapter(client);
        };
        return new MockServices(new MockScenarioAdapter(client), weather,
                new MockAgencyAdapter(client, agencyDAO),
                new MockPaymentGateway(client, SystemClock.getInstance()::now));
    }
}
