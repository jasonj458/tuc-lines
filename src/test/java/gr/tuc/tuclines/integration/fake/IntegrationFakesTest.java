package gr.tuc.tuclines.integration.fake;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import gr.tuc.tuclines.model.users.AgencyRequest;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.interfaces.SeatAssignment;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;

/**
 * Έλεγχοι των fake υλοποιήσεων του integration, χωρίς δίκτυο και χωρίς server.
 */
class IntegrationFakesTest {

    private static final LocalDateTime FROM = LocalDateTime.of(2027, 7, 5, 0, 0);
    private static final LocalDateTime TO = FROM.plusHours(1);

    @Test
    void weatherFakeReturnsStableBulletins() throws IntegrationException {
        FakeWeatherService weather = new FakeWeatherService();

        List<WeatherBulletin> first = weather.fetchBulletins(FROM, TO);

        assertEquals(2, first.size());
        assertEquals(first, weather.fetchBulletins(FROM, TO));
    }

    @Test
    void weatherFakeCanFailAndRecover() {
        FakeWeatherService weather = new FakeWeatherService();
        weather.failWith(new IntegrationException("weather down", true));

        IntegrationException failure = assertThrows(IntegrationException.class,
                () -> weather.fetchBulletins(FROM, TO));
        assertTrue(failure.isTransient());

        weather.clearFailure();
        assertDoesNotThrow(() -> weather.fetchBulletins(FROM, TO));
    }

    @Test
    void agencyFakeReturnsStableRequestsAndRecordsPosts() throws IntegrationException {
        FakeAgencyGateway gateway = new FakeAgencyGateway();
        assertEquals(2, gateway.fetchRequests(FROM, TO).size());
        assertEquals(2, gateway.fetchRequests(FROM, TO, "AG-1").size());

        AgencyRequestResult accepted = AgencyRequestResult.accepted(
                "REQ-1", "BK-1", new BigDecimal("80.00"), new BigDecimal("120.00"), TO);
        AgencyRequestResult rejected = AgencyRequestResult.rejected("REQ-2", "no seats", TO);
        SalesEvent event = new SalesEvent("EV-1", TO, "SOLD", "TRIP-1",
                SalesEvent.Channel.WEB, List.of(new SalesItem("DECK", 2)));

        gateway.postResults(List.of(accepted, rejected));
        gateway.postSalesEvents(List.of(event));

        assertEquals(List.of(accepted, rejected), gateway.postedResults());
        assertEquals(List.of(event), gateway.postedSalesEvents());
    }

    @Test
    void salesEventSenderFakeRecordsAndFails() throws IntegrationException {
        FakeSalesEventSender sender = new FakeSalesEventSender();
        AgencyRequestResult result = AgencyRequestResult.rejected("REQ-1", "invalid", TO);

        sender.postResults(List.of(result));
        assertEquals(List.of(result), sender.postedResults());

        sender.failWith(new IntegrationException("agency down", false));
        IntegrationException failure = assertThrows(IntegrationException.class,
                () -> sender.postResults(List.of(result)));
        assertFalse(failure.isTransient());
    }

    @Test
    void scenarioFakeTracksSelectionAndReset() throws IntegrationException {
        FakeScenarioService scenarios = new FakeScenarioService();

        assertEquals(2, scenarios.listScenarios().size());
        scenarios.selectScenario("weather", LocalDate.of(2027, 7, 5));

        assertEquals("weather", scenarios.selectedScenario());
        assertEquals(LocalDate.of(2027, 7, 5), scenarios.selectedAnchor());
        assertEquals(List.of("weather"), scenarios.selections());

        scenarios.resetRun();
        assertEquals("weather", scenarios.selectedScenario());
        assertEquals(LocalDate.of(2027, 7, 5), scenarios.selectedAnchor());
        assertEquals(1, scenarios.resetCount());
    }

    @Test
    void scenarioFakeCanFail() {
        FakeScenarioService scenarios = new FakeScenarioService();
        scenarios.failWith(new IntegrationException("scenario down", true));

        assertThrows(IntegrationException.class, scenarios::listScenarios);
        assertThrows(IntegrationException.class, () -> scenarios.selectScenario("demo"));
        assertThrows(IntegrationException.class, scenarios::resetRun);
    }

    @Test
    void rejectedResultRequiresReason() {
        assertThrows(IllegalArgumentException.class,
                () -> AgencyRequestResult.rejected("REQ-1", "  ", TO));
    }

    @Test
    void salesEventCopiesItems() {
        List<SalesItem> items = new ArrayList<>(List.of(new SalesItem("DECK", 1)));

        SalesEvent event = new SalesEvent("EV-1", TO, "SOLD", "TRIP-1", SalesEvent.Channel.WEB, items);
        items.clear();

        assertEquals(1, event.items().size());
    }

    @Test
    void salesItemRequiresPositiveQuantity() {
        assertThrows(IllegalArgumentException.class, () -> new SalesItem("DECK", 0));
    }

    @Test
    void filtersByAgencyAndHalfOpenWindowIncludingEqualTimestamps() throws IntegrationException {
        var a = new AgencyRequest("Q1", null, null, null, null);
        var b = new AgencyRequest("Q2", null, null, null, null);
        var c = new AgencyRequest("Q3", null, null, null, null);
        var gateway = new FakeAgencyGateway(List.of(a, b, c),
                r -> r == a ? FROM : TO, r -> r == b ? "A" : "B");
        assertEquals(List.of(b, c), gateway.fetchRequests(FROM, TO));
        assertEquals(List.of(b), gateway.fetchRequests(FROM, TO, "A"));
        assertTrue(gateway.fetchRequests(TO, TO.plusHours(1)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> gateway.fetchRequests(FROM, FROM.plusHours(337)));
        assertThrows(IllegalArgumentException.class, () -> gateway.fetchRequests(FROM, TO, " "));
        gateway.failWith(new IntegrationException("timeout", true));
        assertThrows(IntegrationException.class, () -> gateway.fetchRequests(FROM, TO));
        gateway.clearFailure();
        assertEquals(List.of(b, c), gateway.fetchRequests(FROM, TO));
    }

    @Test
    void weatherExcludesStartAndIncludesEnd() throws IntegrationException {
        var old = FakeWeatherService.sample("OLD", WeatherBulletinKind.SAILING_BAN, null);
        var current = FakeWeatherService.sample("NEW", WeatherBulletinKind.SAILING_BAN, null);
        var service = new FakeWeatherService(List.of(old, current), b -> b == old ? FROM : TO);
        assertEquals(List.of(current), service.fetchBulletins(FROM, TO));
        assertTrue(service.fetchBulletins(TO, TO.plusHours(1)).isEmpty());
    }

    @Test
    void replayReplacesResultsButPreservesFirstEvent() throws IntegrationException {
        var sender = new FakeSalesEventSender();
        var first = AgencyRequestResult.rejected("R", "reason", FROM);
        var second = AgencyRequestResult.accepted("R", "B", null, null, TO);
        var items = List.of(new SalesItem("DECK", 1));
        var sold = new SalesEvent("E", FROM, "SOLD", "T", SalesEvent.Channel.WEB, items);
        var duplicate = new SalesEvent("E", TO, "CANCELLED", "T", SalesEvent.Channel.WEB, items);
        sender.postResults(List.of(first));
        sender.postSalesEvents(List.of(sold));
        sender.failWith(new IntegrationException("timeout", true));
        assertThrows(IntegrationException.class, () -> sender.postResults(List.of(second)));
        assertEquals(List.of(first), sender.postedResults());
        sender.clearFailure();
        assertEquals(2, sender.postResults(List.of(second, second)).stored());
        var report = sender.postSalesEvents(List.of(duplicate));
        assertEquals(List.of(second), sender.postedResults());
        assertEquals(List.of(sold), sender.postedSalesEvents());
        assertEquals(0, report.stored());
        assertEquals(List.of("E"), report.duplicates());
        assertTrue(report.isComplete(List.of("E")));
    }

    @Test
    void reportsSeparatePermanentErrorsFromDuplicates() {
        assertTrue(new ResultsReport(1, List.of(), List.of()).isComplete(1));
        assertFalse(new ResultsReport(0, List.of("R9"), List.of()).isComplete(1));
        assertFalse(new ResultsReport(0, List.of(), List.of("bad status")).isComplete(1));
        assertTrue(new SalesEventsReport(0, List.of("E1"), List.of()).isComplete(List.of("E1")));
        assertFalse(new SalesEventsReport(0, List.of(), List.of("E2")).isComplete(List.of("E2")));
        assertTrue(new ResultsReport(0, null, null).unknownRequestIds().isEmpty());
    }

    @Test
    void acceptedResultCarriesSeatAssignments() {
        var seats = List.of(SeatAssignment.forPassenger(0, "4012"),
                SeatAssignment.forAccommodation(0, 1, "4003"));
        var result = AgencyRequestResult.accepted("R1", "X7K2QP", null, null, TO, seats);

        assertEquals(seats, result.assignments());
        assertTrue(AgencyRequestResult.accepted("R2", "B", null, null, TO).assignments().isEmpty());
        assertTrue(AgencyRequestResult.rejected("R3", "no seats", TO).assignments().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> SeatAssignment.forPassenger(0, " "));
        assertThrows(IllegalArgumentException.class, () -> new SeatAssignment(null, null, null, "4012"));
    }

    @Test
    void rejectsBlankIdsAndUnknownEventTypes() {
        assertThrows(IllegalArgumentException.class, () -> AgencyRequestResult.rejected(" ", "invalid", TO));
        assertThrows(IllegalArgumentException.class,
                () -> new SalesEvent("E", TO, "BAD", "T", SalesEvent.Channel.WEB, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new SalesEvent("", TO, "SOLD", "T", SalesEvent.Channel.WEB, List.of()));
    }

    @Test
    void rejectsMalformedSeatAssignmentForms() {
        assertThrows(IllegalArgumentException.class, () -> new SeatAssignment(0, 1, null, "4012"));
        assertThrows(IllegalArgumentException.class, () -> new SeatAssignment(0, null, 1, "4012"));
        assertThrows(IllegalArgumentException.class, () -> new SeatAssignment(null, 0, null, "4012"));
        assertThrows(IllegalArgumentException.class, () -> SeatAssignment.forPassenger(-1, "4012"));
        assertThrows(IllegalArgumentException.class, () -> SeatAssignment.forAccommodation(-1, 1, "4012"));
        assertThrows(IllegalArgumentException.class, () -> SeatAssignment.forAccommodation(0, 0, "4012"));
        assertThrows(IllegalArgumentException.class, () -> SeatAssignment.forAccommodation(0, -1, "4012"));
        assertEquals(0, SeatAssignment.forPassenger(0, "4012").passengerIndex());
        assertEquals(1, SeatAssignment.forAccommodation(0, 1, "4012").unit());
    }

    @Test
    void reportsDoNotTreatUnaccountedEntriesAsDelivered() {
        assertFalse(new ResultsReport(1, List.of(), List.of()).isComplete(2));
        assertFalse(new ResultsReport(2, List.of(), List.of()).isComplete(1));
        assertFalse(new SalesEventsReport(1, List.of("E2"), List.of()).isComplete(List.of("E1", "E2", "E3")));
        assertTrue(new SalesEventsReport(1, List.of("E2"), List.of()).isComplete(List.of("E1", "E2")));
    }

    @Test
    void salesReportChecksWhichEventIdsWereDuplicates() {
        assertFalse(new SalesEventsReport(0, List.of("UNRELATED-ID"), List.of())
                .isComplete(List.of("E1")));
        assertFalse(new SalesEventsReport(0, List.of("E1", "E1"), List.of())
                .isComplete(List.of("E1", "E2")));
        assertTrue(new SalesEventsReport(0, List.of("E1", "E1"), List.of())
                .isComplete(List.of("E1", "E1")));
    }
}
