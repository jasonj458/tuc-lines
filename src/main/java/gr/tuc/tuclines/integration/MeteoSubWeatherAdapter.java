package gr.tuc.tuclines.integration;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Adapter (GoF): κάνει τον {@link MockServerClient} του μαθήματος να μοιάζει με το δικό μας
 * {@link WeatherService}.
 *
 * <ul>
 *   <li>Target: {@link WeatherService}, αυτό που ζητά το σύστημα.</li>
 *   <li>Adaptee: {@link MockServerClient}, δίνει JSON σε String με snake_case πεδία.</li>
 *   <li>Adapter: αυτή η κλάση. Μετατρέπει χρόνους, JSON και εξαιρέσεις.</li>
 * </ul>
 *
 * <p>Μόνο αυτή η κλάση ξέρει τον πάροχο MeteoSub. Για αλλαγή παρόχου (ΕΜΥ, XML) αρκεί
 * ένας δεύτερος Adapter του ίδιου interface. Οι επαναλήψεις είναι δουλειά του καλούντα,
 * με βάση το {@link IntegrationException#isTransient()}.</p>
 */
public class MeteoSubWeatherAdapter implements WeatherService {

    /** Ο server θέλει πάντα δευτερόλεπτα, π.χ. "2027-07-06T13:00:00". */
    private static final DateTimeFormatter SERVER_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final MockServerClient client;

    public MeteoSubWeatherAdapter(MockServerClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public List<WeatherBulletin> fetchBulletins(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        // Ελέγχει το παράθυρο (from, to] και το όριο των 336 ωρών πριν από την κλήση.
        FetchWindow window = new FetchWindow(fromExclusive, toInclusive);

        // 1. Κλήση στον server: το MockServerException γίνεται δική μας εξαίρεση.
        String json;
        try {
            json = client.getMeteoBulletins(window.from().format(SERVER_TIME), window.to().format(SERVER_TIME));
        } catch (MockServerException e) {
            throw new IntegrationException("Ο καιρός δεν απάντησε: " + e.getMessage(), e.isTransient(), e);
        }

        // 2. Μετατροπή JSON -> WeatherBulletin. Κομμένο ή λάθος κείμενο μετράει ως
        //    προσωρινή βλάβη (§5 του οδηγού): το ίδιο παράθυρο ξαναζητείται αργότερα.
        try {
            Map<String, Object> page = SimpleJson.parseObject(json);
            List<WeatherBulletin> result = new ArrayList<>();
            for (Object item : (List<?>) page.get("bulletins")) {
                result.add(toBulletin((Map<?, ?>) item));
            }
            return result;
        } catch (RuntimeException e) {
            // Πιάνει άκυρο JSON, λάθος τύπους (ClassCast), πεδία που λείπουν και λάθος ημερομηνίες.
            throw new IntegrationException("Άκυρη απάντηση καιρού: " + e.getMessage(), true, e);
        }
    }

    /** Ένα στοιχείο του πίνακα "bulletins" γίνεται ένα {@link WeatherBulletin}. */
    private static WeatherBulletin toBulletin(Map<?, ?> b) {
        Long wind = (Long) b.get("wind_bft");
        return new WeatherBulletin(
                (String) b.get("bulletin_id"),
                (String) b.get("port_code"),
                time(b, "issued_at"),
                kind((String) b.get("kind")),
                time(b, "valid_from"),
                time(b, "valid_to"),
                // toIntExact: ένας τεράστιος αριθμός πετά εξαίρεση αντί να «τυλιχτεί» σε λάθος τιμή.
                wind == null ? null : Math.toIntExact(wind),
                (String) b.get("supersedes"));
    }

    /** Τα ονόματα του MeteoSub αντιστοιχίζονται στο δικό μας enum. */
    private static WeatherBulletinKind kind(String value) {
        if ("DEPARTURE_BAN".equals(value)) {
            return WeatherBulletinKind.SAILING_BAN;
        }
        if ("WIND_FORECAST".equals(value)) {
            return WeatherBulletinKind.WIND_FORECAST;
        }
        throw new IllegalArgumentException("Άγνωστο kind: " + value);
    }

    private static LocalDateTime time(Map<?, ?> b, String field) {
        return LocalDateTime.parse((String) Objects.requireNonNull(b.get(field), field));
    }
}
