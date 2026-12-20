package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import gr.tuc.plh302.mock.MockServerClient;
import gr.tuc.plh302.mock.MockServerException;
import gr.tuc.plh302.mock.SimpleJson;
import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.SeatAssignment;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;

/** Tests των adapters σεναρίου, πρακτορείων και δηλώσεων χωρίς server: ο client είναι υποκλάση που δίνει έτοιμο κείμενο. */
class MockServiceAdaptersTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2027, 7, 5, 9, 0);
    private static final LocalDateTime TO = LocalDateTime.of(2027, 7, 5, 10, 0);

    /** Ψεύτικος client: δεν ανοίγει σύνδεση· θυμάται τι στάλθηκε και δίνει την προγραμματισμένη απάντηση. */
    private static class StubClient extends MockServerClient {
        String reply = "{}";
        MockServerException error;
        String sentBody;
        String sentFrom;
        String sentTo;
        String sentAgency;
        String sessionScenario;
        String sessionAnchor;
        boolean resetCalled;

        StubClient() {
            super("http://localhost", "test-key", 1);
        }

        private String answer() throws MockServerException {
            if (error != null) {
                throw error;
            }
            return reply;
        }

        @Override
        public String getScenarios() throws MockServerException {
            return answer();
        }

        @Override
        public String setSession(String scenario, String anchor) throws MockServerException {
            sessionScenario = scenario;
            sessionAnchor = anchor;
            return answer();
        }

        @Override
        public String resetRun() throws MockServerException {
            resetCalled = true;
            return answer();
        }

        @Override
        public String getAgencyRequests(String fromIso, String toIso) throws MockServerException {
            sentFrom = fromIso;
            sentTo = toIso;
            return answer();
        }

        @Override
        public String getAgencyRequests(String fromIso, String toIso, String agencyCode) throws MockServerException {
            sentAgency = agencyCode;
            return getAgencyRequests(fromIso, toIso);
        }

        @Override
        public String postResults(String resultsJson) throws MockServerException {
            sentBody = resultsJson;
            return answer();
        }

        @Override
        public String postSalesEvents(String eventsJson) throws MockServerException {
            sentBody = eventsJson;
            return answer();
        }
    }

    private static MockServerException unavailable() {
        return new MockServerException(503, "{\"detail\":\"down\"}", "GET: HTTP 503");
    }

    // ---------------- σενάρια ----------------

    @Test
    void scenariosAreListedAndSelectedWithTheAnchorDate() throws Exception {
        StubClient client = new StubClient();
        client.reply = "[{\"id\":\"dev-basic\",\"title\":\"Βασικό\"},\"dev-faults\"]";
        MockScenarioAdapter adapter = new MockScenarioAdapter(client);

        assertEquals(List.of(new ScenarioInfo("dev-basic", "Βασικό"), new ScenarioInfo("dev-faults", "")),
                adapter.listScenarios());

        adapter.selectScenario("dev-basic", LocalDate.of(2026, 12, 1));
        assertEquals("dev-basic", client.sessionScenario);
        assertEquals("2026-12-01", client.sessionAnchor);
        adapter.selectScenario("dev-basic");                        // χωρίς anchor: ισχύει η προεπιλογή του σεναρίου
        assertNull(client.sessionAnchor);

        adapter.resetRun();
        assertTrue(client.resetCalled);
    }

    @Test
    void scenarioFailuresKeepTheTransientFlag() {
        StubClient client = new StubClient();
        MockScenarioAdapter adapter = new MockScenarioAdapter(client);

        client.error = unavailable();
        assertTrue(assertThrows(IntegrationException.class, () -> adapter.resetRun()).isTransient());
        client.error = new MockServerException(404, "{\"detail\":\"unknown scenario\"}", "PUT: HTTP 404");
        assertFalse(assertThrows(IntegrationException.class,
                () -> adapter.selectScenario("nope", null)).isTransient());

        client.error = null;
        client.reply = "{\"not\":\"a list\"}";
        assertTrue(assertThrows(IntegrationException.class, () -> adapter.listScenarios()).isTransient());
    }

    // ---------------- αιτήματα πρακτορείων ----------------

    private static final String REQUESTS = """
            {"from": "2027-07-05T09:00:00", "to": "2027-07-05T10:00:00", "count": 5, "requests": [
              {"requestId": "R1", "agencyCode": "AEGH", "type": "RESERVE", "createdAt": "2027-07-05T09:10:00",
               "agencyRef": "AEGH-0001", "accommodations": [{"category": "DECK", "quantity": 2}]},
              {"requestId": "R2", "agencyCode": "AEGH", "type": "ISSUE", "createdAt": "2027-07-05T09:20:00"},
              {"requestId": "R3", "agencyCode": "NOPE", "type": "CANCEL", "createdAt": "2027-07-05T09:30:00"},
              {"requestId": "R4", "type": "SETTLEMENT", "createdAt": "2027-07-05T09:40:00", "amount": 1500.0},
              {"type": "RESERVE", "createdAt": "2027-07-05T09:50:00"},
              {"requestId": "R6", "type": "TELEPORT", "createdAt": "2027-07-05T09:55:00"}
            ]}
            """;

    private static InMemoryDAOFactory daosWithAgency() {
        InMemoryDAOFactory daos = new InMemoryDAOFactory();
        daos.getAgencyDAO().save("AG1", new Agency("AG1", "Αιγαίο", null, "AEGH", null, true,
                new AgencyWallet(null, null)));
        return daos;
    }

    @Test
    void requestsBecomeAgencyRequestsAndMalformedOnesAreReportedNotReturned() throws Exception {
        StubClient client = new StubClient();
        client.reply = REQUESTS;
        InMemoryDAOFactory daos = daosWithAgency();
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daos.getAgencyDAO());

        List<AgencyRequest> requests = adapter.fetchRequests(FROM, TO);

        assertEquals("2027-07-05T09:00:00", client.sentFrom);
        assertEquals("2027-07-05T10:00:00", client.sentTo);
        assertEquals(List.of("R1", "R2", "R3", "R4"), requests.stream().map(AgencyRequest::getRequestId).toList());
        assertEquals(AgencyRequestType.BOOK, requests.get(0).getRequestType());         // RESERVE → BOOK
        assertEquals(AgencyRequestType.ISSUE, requests.get(1).getRequestType());
        assertEquals(LocalDateTime.of(2027, 7, 5, 9, 10), requests.get(0).getReceivedAt());
        assertEquals(AgencyRequestStatus.RECEIVED, requests.get(0).getStatus());
        assertSame(daos.getAgencyDAO().findById("AG1").orElseThrow(), requests.get(0).getAgency());
        assertNull(requests.get(2).getAgency());                    // άγνωστο πρακτορείο: το απορρίπτει η αλυσίδα ελέγχων
        assertNull(requests.get(3).getAgency());                    // το SETTLEMENT του παραδείγματος δεν έχει agencyCode
        assertEquals(2, adapter.takeMalformed().size());           // χωρίς requestId και με άγνωστο είδος
        assertTrue(adapter.takeMalformed().isEmpty());
    }

    /** Τα αιτήματα του §3.2 του οδηγού με όλα τους τα πεδία. */
    private static final String FULL_REQUESTS = """
            {"requests": [
              {"requestId": "F1", "agencyCode": "AEGH", "type": "RESERVE", "createdAt": "2027-07-05T09:10:00",
               "agencyRef": "AEGH-0001", "sailing": {"sailingId": "T101-20270706"},
               "accommodations": [{"category": "SEAT", "quantity": 2},
                                  {"category": "CABIN_4", "quantity": 1, "occupantsPerCabin": 3}],
               "vehicles": [{"category": "MOTO", "quantity": 1}], "infantsWithoutSeat": 1},
              {"requestId": "F2", "agencyCode": "AEGH", "type": "ISSUE", "createdAt": "2027-07-05T09:20:00",
               "agencyRef": "AEGH-0001",
               "passengers": [
                 {"index": 1, "firstName": "Ελένη", "lastName": "Παππά", "birthDate": "1985-03-02",
                  "idDocument": "AK123456", "discountCategory": "RESIDENT", "accommodationIndex": 1, "cabinNo": 1},
                 {"index": 2, "firstName": "Νίκος", "lastName": "Παππάς", "birthDate": "2026-01-10",
                  "idDocument": "B1", "discountCategory": "INFANT", "accommodationIndex": null}],
               "vehicles": [{"index": 1, "category": "MOTO", "plateNumber": "HKA-12", "driverIndex": 1}]},
              {"requestId": "F3", "agencyCode": "AEGH", "type": "CANCEL", "createdAt": "2027-07-05T09:30:00",
               "agencyRef": "AEGH-0001", "passengerIndexes": [2]},
              {"requestId": "F4", "agencyCode": "AEGH", "type": "SETTLEMENT", "createdAt": "2027-07-05T09:40:00",
               "amount": 1500.5, "currency": "EUR", "paymentReference": "TRF-1"},
              {"requestId": "F5", "agencyCode": "AEGH", "type": "RESERVE", "createdAt": "2027-07-05T09:50:00",
               "agencyRef": "AEGH-0002", "sailing": {"sailingId": null},
               "accommodations": [{"category": "SUITE", "quantity": 1}]}
            ]}
            """;

    @Test
    void requestContentIsReadIntoTheModelAndBadContentBecomesAProblem() throws Exception {
        StubClient client = new StubClient();
        client.reply = FULL_REQUESTS;
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daosWithAgency().getAgencyDAO());

        List<AgencyRequest> requests = adapter.fetchRequests(FROM, TO);

        AgencyRequestDetails reserve = requests.get(0).getDetails();
        assertEquals("T101-20270706", reserve.sailingId());
        assertEquals(new AgencyRequestDetails.Accommodation(SeatCategory.NUMBERED_SEAT, 2, 1),
                reserve.accommodations().get(0));
        assertEquals(new AgencyRequestDetails.Accommodation(SeatCategory.CABIN_4_BED, 1, 3),
                reserve.accommodations().get(1));
        assertEquals(new AgencyRequestDetails.VehicleCount(VehicleCategory.MOTORCYCLE, 1), reserve.vehicleCounts().get(0));
        assertEquals(1, reserve.infantsWithoutSeat());

        AgencyRequestDetails issue = requests.get(1).getDetails();
        assertNull(issue.problem());
        assertEquals("Ελένη Παππά", issue.passengers().get(0).fullName());
        assertEquals(PassengerCategory.ISLAND_RESIDENT, issue.passengers().get(0).category());
        assertEquals(PassengerCategory.INFANT, issue.passengers().get(1).category());
        assertNull(issue.passengers().get(1).accommodationIndex());          // βρέφος χωρίς θέση
        assertEquals(1, issue.vehicles().get(0).driverIndex());

        assertEquals(List.of(2), requests.get(2).getDetails().passengerIndexes());
        assertEquals(new BigDecimal("1500.50"), requests.get(3).getDetails().amount());
        assertTrue(requests.get(4).getDetails().problem().contains("SUITE"));   // απορρίπτεται, δεν σκάει
    }

    @Test
    void anOverlappingFetchReturnsTheRequestAlreadyHeldByTheAgency() throws Exception {
        StubClient client = new StubClient();
        client.reply = REQUESTS;
        InMemoryDAOFactory daos = daosWithAgency();
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daos.getAgencyDAO());
        AgencyRequest first = adapter.fetchRequests(FROM, TO).get(0);
        first.setStatus(AgencyRequestStatus.ACCEPTED);              // έχει ήδη επεξεργαστεί

        AgencyRequest again = adapter.fetchRequests(FROM, TO).get(0);

        assertSame(first, again);
        assertEquals(AgencyRequestStatus.ACCEPTED, again.getStatus());
        assertEquals(2, daos.getAgencyDAO().findById("AG1").orElseThrow().getRequests().size());   // R1 και R2
    }

    @Test
    void malformedDiagnosticsBelongToTheLastFetchOnly() throws Exception {
        StubClient client = new StubClient();
        client.reply = REQUESTS;
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daosWithAgency().getAgencyDAO());
        adapter.fetchRequests(FROM, TO);
        client.reply = "{\"requests\": []}";
        adapter.fetchRequests(FROM, TO);

        assertTrue(adapter.takeMalformed().isEmpty());
    }

    @Test
    void aBlankAgencyCodeIsRejectedBeforeTheCall() {
        MockAgencyAdapter adapter = new MockAgencyAdapter(new StubClient(), daosWithAgency().getAgencyDAO());

        assertThrows(IllegalArgumentException.class, () -> adapter.fetchRequests(FROM, TO, " "));
    }

    @Test
    void requestsOfOneAgencyUseTheAgencyParameter() throws Exception {
        StubClient client = new StubClient();
        client.reply = "{\"requests\": []}";
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daosWithAgency().getAgencyDAO());

        assertTrue(adapter.fetchRequests(FROM, TO, "AEGH").isEmpty());
        assertEquals("AEGH", client.sentAgency);
    }

    @Test
    void brokenRequestPagesAreTransientFailures() {
        StubClient client = new StubClient();
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daosWithAgency().getAgencyDAO());

        for (String broken : List.of("{\"requests\": [{\"requestId\": \"R1\", ", "not json", "{\"count\": 1}",
                "{\"requests\": {}}")) {
            client.reply = broken;
            assertTrue(assertThrows(IntegrationException.class, () -> adapter.fetchRequests(FROM, TO))
                    .isTransient(), broken);
        }
        client.error = unavailable();
        assertTrue(assertThrows(IntegrationException.class, () -> adapter.fetchRequests(FROM, TO)).isTransient());
        assertThrows(IllegalArgumentException.class,                    // πάνω από 336 ώρες: λάθος δικό μας, δεν φτάνει στον server
                () -> adapter.fetchRequests(FROM.minusDays(30), TO));
    }

    @Test
    void failedAgencyLookupLeavesNoPartialLinksOnEarlierAgency() {
        StubClient client = new StubClient();
        client.reply = """
                {"requests": [
                  {"requestId": "R1", "agencyCode": "AEGH", "type": "RESERVE", "createdAt": "2027-07-05T09:10:00"},
                  {"requestId": "R2", "agencyCode": "FAIL", "type": "ISSUE", "createdAt": "2027-07-05T09:20:00"}
                ]}
                """;
        InMemoryDAOFactory daos = daosWithAgency();
        AgencyDAO delegate = daos.getAgencyDAO();
        int[] findAllCalls = {0};
        AgencyDAO failingOnSecondLookup = new AgencyDAO() {
            @Override
            public void save(String id, Agency entity) {
                delegate.save(id, entity);
            }

            @Override
            public java.util.Optional<Agency> findById(String id) {
                return delegate.findById(id);
            }

            @Override
            public List<Agency> findAll() {
                findAllCalls[0]++;
                if (findAllCalls[0] >= 2) {
                    throw new RuntimeException("dao failure");
                }
                return delegate.findAll();
            }

            @Override
            public void delete(String id) {
                delegate.delete(id);
            }
        };
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, failingOnSecondLookup);

        assertThrows(IntegrationException.class, () -> adapter.fetchRequests(FROM, TO));
        assertTrue(delegate.findById("AG1").orElseThrow().getRequests().isEmpty());
    }

    @Test
    void nonObjectRequestItemIsRecordedAsMalformedWithoutAbortingBatch() throws Exception {
        StubClient client = new StubClient();
        client.reply = "{\"requests\": [\"bad\", {\"requestId\": \"R1\", \"type\": \"RESERVE\", "
                + "\"createdAt\": \"2027-07-05T09:15:00\", \"agencyCode\": \"AG1\"}]}";
        MockAgencyAdapter adapter = new MockAgencyAdapter(client, daosWithAgency().getAgencyDAO());

        List<AgencyRequest> valid = adapter.fetchRequests(FROM, TO);
        assertEquals(1, valid.size());
        assertEquals("R1", valid.get(0).getRequestId());
        assertEquals(1, adapter.takeMalformed().size());
    }

    // ---------------- αποτελέσματα και δηλώσεις ----------------

    @Test
    void resultsAreSentInTheServerFormatAndTheReportIsChecked() throws Exception {
        StubClient client = new StubClient();
        client.reply = "{\"stored\": 2, \"unknownRequestIds\": [\"X9\"], \"errors\": []}";
        MockSalesEventSender sender = new MockSalesEventSender(client);

        ResultsReport report = sender.postResults(List.of(
                AgencyRequestResult.accepted("R1", "X7K2QP", new BigDecimal("1E+3"), new BigDecimal("12.5"), TO,
                        List.of(new SeatAssignment(0, null, null, "4012"), new SeatAssignment(null, 1, 2, "C-17"))),
                AgencyRequestResult.rejected("R5", "Δεν υπάρχει διαθεσιμότητα", TO)));

        assertEquals(2, report.stored());
        assertEquals(List.of("X9"), report.unknownRequestIds());
        assertFalse(report.isComplete(2));                          // άγνωστο requestId: δεν είναι πλήρης παρτίδα

        List<?> results = (List<?>) SimpleJson.parseObject(client.sentBody).get("results");
        Map<?, ?> accepted = (Map<?, ?>) results.get(0);
        assertEquals("ACCEPTED", accepted.get("status"));
        assertEquals("2027-07-05T10:00:00", accepted.get("processedAt"));
        assertEquals(1000.0, ((Number) accepted.get("netAmount")).doubleValue());   // όχι «1E+3»
        assertEquals(12.5, ((Number) accepted.get("walletBalance")).doubleValue());
        List<?> seats = (List<?>) accepted.get("assignments");
        assertEquals(2, seats.size());
        assertEquals("4012", ((Map<?, ?>) seats.get(0)).get("seat"));
        assertFalse(((Map<?, ?>) seats.get(0)).containsKey("unit"));                // τα null πεδία δεν στέλνονται
        assertEquals(2L, ((Number) ((Map<?, ?>) seats.get(1)).get("unit")).longValue());
        Map<?, ?> rejected = (Map<?, ?>) results.get(1);
        assertEquals("Δεν υπάρχει διαθεσιμότητα", rejected.get("reason"));
        assertFalse(rejected.containsKey("assignments"));
    }

    @Test
    void salesEventsAreSentInTheServerFormatAndDuplicatesAreReported() throws Exception {
        StubClient client = new StubClient();
        client.reply = "{\"stored\": 0, \"duplicates\": [\"E-1\"], \"unknownSailing\": []}";
        MockSalesEventSender sender = new MockSalesEventSender(client);

        SalesEventsReport report = sender.postSalesEvents(List.of(new SalesEvent("E-1", TO, "SOLD",
                "T101-20270706", SalesEvent.Channel.WEB, List.of(new SalesItem("SEAT", 2)))));

        assertEquals(List.of("E-1"), report.duplicates());
        assertTrue(report.isComplete(List.of("E-1")));              // διπλότυπο μετά από retry: η πρώτη αποστολή πέτυχε
        Map<?, ?> event = (Map<?, ?>) ((List<?>) SimpleJson.parseObject(client.sentBody).get("events")).get(0);
        assertEquals("E-1", event.get("eventId"));
        assertEquals("WEB", event.get("channel"));
        assertEquals("T101-20270706", event.get("sailingId"));
        Map<?, ?> item = (Map<?, ?>) ((List<?>) event.get("items")).get(0);
        assertEquals("SEAT", item.get("category"));
        assertEquals(2L, ((Number) item.get("quantity")).longValue());
    }

    @Test
    void sendingFailuresAreTransientOrPermanentAsTheServerSaysAndBadRepliesAreTransient() {
        StubClient client = new StubClient();
        MockSalesEventSender sender = new MockSalesEventSender(client);
        List<SalesEvent> events = List.of(new SalesEvent("E-1", TO, "CANCELLED", "T101-20270706",
                SalesEvent.Channel.TICKET_OFFICE, List.of(new SalesItem("DECK", 1))));

        client.error = unavailable();
        assertTrue(assertThrows(IntegrationException.class, () -> sender.postSalesEvents(events)).isTransient());
        client.error = new MockServerException(422, "{\"detail\":\"invalid\"}", "POST: HTTP 422");
        assertFalse(assertThrows(IntegrationException.class, () -> sender.postSalesEvents(events)).isTransient());

        client.error = null;
        for (String broken : List.of("{\"stored\": \"many\"}", "{\"stored\": 1.5, \"duplicates\": [], \"unknownSailing\": []}",
                "{\"stored\": 1}", "{\"stored\": 1, \"duplicates\": [7], \"unknownSailing\": []}",
                "{\"stored\": 1, \"duplicates\": {}, \"unknownSailing\": []}")) {
            client.reply = broken;
            assertTrue(assertThrows(IntegrationException.class, () -> sender.postSalesEvents(events)).isTransient(),
                    broken);
        }
        client.reply = "{\"stored\": 1";
        assertTrue(assertThrows(IntegrationException.class, () -> sender.postResults(List.of())).isTransient());
    }
}
