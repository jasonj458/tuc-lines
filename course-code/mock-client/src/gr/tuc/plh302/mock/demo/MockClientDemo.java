package gr.tuc.plh302.mock.demo;

import java.util.List;
import java.util.Map;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;

/**
 * Παράδειγμα χρήσης του client. Εκτέλεση: {@code java -jar tucmock-client.jar <api-key>}
 */
public final class MockClientDemo {

    private MockClientDemo() {
    }

    public static void main(String[] args) {
        String key = args.length > 0 ? args[0] : "demo-key";
        MockServerClient client = new MockServerClient(MockServerClient.DEFAULT_URL, key, 5);
        try {
            Map<String, Object> team = SimpleJson.parseObject(client.getTeam());
            System.out.println("Team " + team.get("team") + ", scenario " + team.get("scenario") + ", D+0 " + team.get("anchor"));

            Map<?, ?> sim = (Map<?, ?>) team.get("suggestedSimulation");
            String from = sim.get("start").toString();
            String to = from.substring(0, 11) + "23:00:00";
            System.out.println("\nAgency requests " + from + " .. " + to + ":");
            List<?> requests = (List<?>) SimpleJson.parseObject(client.getAgencyRequests(from, to)).get("requests");
            for (Object o : requests) {
                Map<?, ?> r = (Map<?, ?>) o;
                System.out.println("  " + r.get("requestId") + " " + r.get("type") + " " + r.get("agencyCode"));
            }

            System.out.println("\nMeteoSub (JSON):\n" + client.getMeteoBulletins(from, to));
            String apo = from.substring(8, 10) + "/" + from.substring(5, 7) + "/" + from.substring(0, 4) + " 00:00";
            String eos = apo.substring(0, 11) + "23:00";
            System.out.println("\nHNMS (XML):\n" + client.getHnmsDeltia(apo, eos));
        } catch (MockServerException e) {
            // ο server προσομοιώνει σφάλματα: ξαναδοκιμάστε
            System.out.println("Call failed (HTTP " + e.getStatus() + ", transient=" + e.isTransient() + "): " + e.getMessage());
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid response (truncated or malformed): " + e.getMessage());
        }
    }
}
