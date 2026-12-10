package gr.tuc.tuclines.integration.fake;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.model.operations.WeatherBulletin;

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
        assertSame(first, weather.fetchBulletins(FROM, TO));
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
}
