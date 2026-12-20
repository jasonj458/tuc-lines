package gr.tuc.tuclines.integration;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.ScenarioService;

/**
 * Adapter (GoF): το {@link ScenarioService} πάνω στις ρυθμίσεις της ομάδας του mock server (§6 του οδηγού).
 *
 * <p>Παραδοχή: ο οδηγός δεν δείχνει τη μορφή της λίστας σεναρίων. Δεχόμαστε αντικείμενα με πεδίο
 * {@code id} (ή {@code name}/{@code scenario}) και περιγραφή {@code title} (ή {@code description}),
 * ή απλά κείμενα. Αν η πραγματική απάντηση διαφέρει, αλλάζει μόνο η μέθοδος {@code toInfo}.</p>
 */
public class MockScenarioAdapter implements ScenarioService {

    private static final String WHAT = "Η υπηρεσία σεναρίων";

    private final MockServerClient client;

    public MockScenarioAdapter(MockServerClient client) {
        this.client = Objects.requireNonNull(client, "client");
    }

    @Override
    public List<ScenarioInfo> listScenarios() throws IntegrationException {
        String json;
        try {
            json = client.getScenarios();
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
        try {
            Object parsed = SimpleJson.parse(json);
            List<?> items;
            if (parsed instanceof List<?> list) {
                items = list;
            } else if (parsed instanceof Map<?, ?> map) {
                items = MockReplies.list(map, "scenarios");
            } else {
                throw new IllegalArgumentException("αναμενόταν λίστα σεναρίων");
            }
            List<ScenarioInfo> scenarios = new ArrayList<>();
            for (Object item : items) {
                scenarios.add(toInfo(item));
            }
            return scenarios;
        } catch (RuntimeException e) {
            throw MockReplies.invalid("σεναρίων", e);
        }
    }

    @Override
    public void selectScenario(String scenarioId, LocalDate anchor) throws IntegrationException {
        if (Objects.requireNonNull(scenarioId, "scenarioId").isBlank()) {
            throw new IllegalArgumentException("scenarioId must not be blank");
        }
        try {
            client.setSession(scenarioId, anchor == null ? null : anchor.toString());     // yyyy-MM-dd
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);          // π.χ. 404 για άγνωστο σενάριο: μόνιμη αποτυχία
        }
    }

    @Override
    public void resetRun() throws IntegrationException {
        try {
            client.resetRun();
        } catch (MockServerException e) {
            throw MockReplies.failed(WHAT, e);
        }
    }

    private static ScenarioInfo toInfo(Object item) {
        if (item instanceof String) {
            return new ScenarioInfo((String) item, "");
        }
        Map<?, ?> map = (Map<?, ?>) item;
        String id = firstText(map, "id", "name", "scenario");
        if (id == null) {
            throw new IllegalArgumentException("σενάριο χωρίς αναγνωριστικό");
        }
        return new ScenarioInfo(id, firstText(map, "title", "description"));
    }

    private static String firstText(Map<?, ?> map, String... fields) {
        for (String field : fields) {
            String value = MockReplies.text(map, field);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }
}
