package gr.tuc.tuclines.integration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.xml.sax.SAXException;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

/** Μετατρέπει τα XML δελτία ΕΜΥ στους τύπους της υπηρεσίας καιρού. */
public final class HnmsWeatherAdapter implements WeatherService {
    private static final DateTimeFormatter SERVER_TIME =
            DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").withResolverStyle(ResolverStyle.STRICT);
    private final MockServerClient client;

    public HnmsWeatherAdapter(MockServerClient client) {
        this.client = Objects.requireNonNull(client);
    }

    @Override
    public List<WeatherBulletin> fetchBulletins(LocalDateTime fromExclusive, LocalDateTime toInclusive)
            throws IntegrationException {
        var window = new FetchWindow(fromExclusive, toInclusive);
        try {
            return parse(client.getHnmsDeltia(window.from().format(SERVER_TIME), window.to().format(SERVER_TIME)));
        } catch (MockServerException failure) {
            throw new IntegrationException("Η υπηρεσία ΕΜΥ δεν απάντησε: " + failure.getMessage(),
                    failure.isTransient(), failure);
        } catch (ParserConfigurationException failure) {
            throw new IntegrationException("Σφάλμα ρυθμίσεων XML ΕΜΥ: " + failure.getMessage(), false, failure);
        } catch (SAXException | IOException | RuntimeException failure) {
            throw new IntegrationException("Άκυρη απάντηση της ΕΜΥ: " + failure.getMessage(), true, failure);
        }
    }

    private static List<WeatherBulletin> parse(String xml)
            throws ParserConfigurationException, SAXException, IOException {
        var root = MockXml.parse(xml);
        if (!"deltia".equals(root.getTagName())) {
            throw new IllegalArgumentException("Λείπει η λίστα δελτίων.");
        }
        var result = new ArrayList<WeatherBulletin>();
        for (var child = root.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element bulletin) {
                if (!"deltio".equals(bulletin.getTagName())) {
                    throw new IllegalArgumentException("Άγνωστο στοιχείο: " + bulletin.getTagName());
                }
                result.add(toBulletin(bulletin));
            } else if (child.getNodeValue() != null && !child.getNodeValue().isBlank()) {
                throw new IllegalArgumentException("Μη αναμενόμενο κείμενο στη λίστα δελτίων.");
            }
        }
        return List.copyOf(result);
    }

    private static WeatherBulletin toBulletin(Element bulletin) {
        WeatherBulletinKind kind = switch (bulletin.getAttribute("eidos")) {
            case "APAGOREYSI_APOPLOY" -> WeatherBulletinKind.SAILING_BAN;
            case "PROGNOSI_ANEMOY" -> WeatherBulletinKind.WIND_FORECAST;
            default -> throw new IllegalArgumentException("Άγνωστο είδος δελτίου.");
        };
        String wind = bulletin.getAttribute("mpofor").strip();
        String replaces = bulletin.getAttribute("antikathista").strip();
        return new WeatherBulletin(bulletin.getAttribute("kodikos"), bulletin.getAttribute("limani"),
                LocalDateTime.parse(bulletin.getAttribute("ekdosi"), SERVER_TIME), kind,
                LocalDateTime.parse(bulletin.getAttribute("isxys_apo"), SERVER_TIME),
                LocalDateTime.parse(bulletin.getAttribute("isxys_eos"), SERVER_TIME),
                wind.isBlank() ? null : Integer.valueOf(wind), replaces.isBlank() ? null : replaces);
    }
}
