package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.integration.fake.FakeSalesEventSender;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Επανεκκίνηση και απώλεια απάντησης στη δήλωση πωλήσεων: το checkpoint κρατά τα ίδια
 * εκκρεμή eventId, δεν ξαναστέλνει επιβεβαιωμένα γεγονότα και ξεχωρίζει το ρητό reset.
 */
class SalesEventReporterRestartTest {

    @TempDir
    Path storage;

    private JsonDAOFactory daos;
    private BookingLifecycleService bookings;
    private RecordingSender sender;
    private AtomicReference<SalesEventReporter.State> lastCheckpoint;
    private SalesEventReporter reporter;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = seed(storage);
        bookings = lifecycle(daos);
        sender = new RecordingSender();
        lastCheckpoint = new AtomicReference<>();
        reporter = durableReporter(daos, sender, lastCheckpoint, daos.salesState().orElse(null));
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void missingSalesStateStartsAFreshReporter() throws Exception {
        confirm(book(SeatCategory.DECK));

        reporter.report();

        assertEquals(List.of("SE0000001"), sender.attemptedIds());
        assertEquals(0, reporter.pending());
        assertTrue(daos.salesState().isPresent());
    }

    @Test
    void failedSendKeepsTheSamePendingIdsAndOccurredAtAfterRestart() throws Exception {
        confirm(book(SeatCategory.DECK));
        sender.failBeforeStore(new IntegrationException("server down", true));

        reporter.report();
        assertEquals(1, reporter.pending());
        List<SalesEvent> firstAttempt = sender.lastAttempt();
        assertEquals(List.of("SE0000001"), ids(firstAttempt));
        LocalDateTime originalTime = firstAttempt.get(0).occurredAt();
        SalesEventReporter.State checkpoint = requireCheckpoint();

        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusHours(2));
        sender.clearFailure();
        SalesEventReporter restarted = restartFrom(checkpoint);

        restarted.report();

        assertEquals(0, restarted.pending());
        assertEquals(List.of(List.of("SE0000001"), List.of("SE0000001")), sender.attemptedIdBatches());
        assertEquals(originalTime, sender.lastAttempt().get(0).occurredAt());
        assertEquals(List.of("SE0000001"), ids(sender.server.postedSalesEvents()));
    }

    @Test
    void lostResponseAfterTheServerStoredTheBatchRetriesTheSameIdsAfterRestart() throws Exception {
        confirm(book(SeatCategory.DECK));
        sender.loseNextResponse();

        reporter.report();
        assertEquals(1, reporter.pending());
        assertEquals(List.of("SE0000001"), ids(sender.server.postedSalesEvents()));
        SalesEventReporter.State checkpoint = requireCheckpoint();

        SalesEventReporter restarted = restartFrom(checkpoint);
        restarted.report();

        assertEquals(0, restarted.pending());
        assertEquals(List.of(List.of("SE0000001"), List.of("SE0000001")), sender.attemptedIdBatches());
        assertEquals(1, sender.server.postedSalesEvents().size());
        assertEquals(List.of("SE0000001"), sender.lastReport().duplicates());
        assertEquals(0, sender.lastReport().stored());
    }

    @Test
    void confirmedEventsAreNotReplayedAfterRestart() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        assertEquals(List.of("SE0000001"), ids(sender.server.postedSalesEvents()));
        SalesEventReporter.State checkpoint = requireCheckpoint();

        SalesEventReporter restarted = restartFrom(checkpoint);
        List<String> log = restarted.report();

        assertEquals(0, restarted.pending());
        assertTrue(log.isEmpty());
        assertEquals(1, sender.attempts.size());
        assertEquals(List.of("SE0000001"), ids(sender.server.postedSalesEvents()));
    }

    @Test
    void nextEventIdsIncreaseAfterRestart() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        SalesEventReporter.State checkpoint = requireCheckpoint();

        SalesEventReporter restarted = restartFrom(checkpoint);
        confirm(book(SeatCategory.NUMBERED_SEAT));
        restarted.report();

        assertEquals(List.of("SE0000001", "SE0000002"), ids(sender.server.postedSalesEvents()));
        assertEquals(List.of(List.of("SE0000001"), List.of("SE0000002")), sender.attemptedIdBatches());
    }

    @Test
    void restartRetriesOnlyUnconfirmedIdsAndDoesNotReplayConfirmedSales() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        confirm(book(SeatCategory.NUMBERED_SEAT));
        sender.failBeforeStore(new IntegrationException("server down", true));
        reporter.report();
        assertEquals(1, reporter.pending());
        assertEquals(List.of("SE0000002"), ids(sender.lastAttempt()));
        SalesEventReporter.State checkpoint = requireCheckpoint();

        sender.clearFailure();
        SalesEventReporter restarted = restartFrom(checkpoint);
        restarted.report();

        assertEquals(0, restarted.pending());
        assertEquals(List.of("SE0000001", "SE0000002"), ids(sender.server.postedSalesEvents()));
        assertEquals(List.of(List.of("SE0000001"), List.of("SE0000002"), List.of("SE0000002")),
                sender.attemptedIdBatches());
    }

    @Test
    void jsonCheckpointReloadRetriesPendingIdsAndContinuesTheSequence() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        confirm(book(SeatCategory.NUMBERED_SEAT));
        sender.failBeforeStore(new IntegrationException("server down", true));
        reporter.report();
        assertTrue(daos.salesState().isPresent());

        JsonDAOFactory reopened = new JsonDAOFactory(storage);
        assertTrue(reopened.salesState().isPresent());
        sender.clearFailure();
        SalesEventReporter restarted = durableReporter(reopened, sender, lastCheckpoint, reopened.salesState().orElse(null));
        restarted.report();

        assertEquals(0, restarted.pending());
        assertEquals(List.of("SE0000001", "SE0000002"), ids(sender.server.postedSalesEvents()));

        BookingLifecycleService reopenedBookings = lifecycle(reopened);
        confirm(reopenedBookings, book(reopenedBookings, SeatCategory.DECK));
        restarted.report();

        assertEquals(List.of("SE0000001", "SE0000002", "SE0000003"), ids(sender.server.postedSalesEvents()));
    }

    @Test
    void explicitResetIsDistinctFromRestartAndRedeclaresFromTheFirstId() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        SalesEventReporter.State afterConfirm = requireCheckpoint();

        SalesEventReporter restarted = restartFrom(afterConfirm);
        restarted.report();
        assertEquals(1, sender.attempts.size());                 // επανεκκίνηση: καμία επανάληψη

        restarted.reset();                                       // νέα εκτέλεση: ο server ξεκινά από την αρχή
        sender.server.clearPosted();
        sender.attempts.clear();
        restarted.report();

        assertEquals(List.of("SE0000001"), sender.attemptedIds());
        assertEquals(List.of("SOLD"), sender.server.postedSalesEvents().stream().map(SalesEvent::type).toList());
    }

    @Test
    void resetCheckpointSurvivesRestartAndDoesNotRestoreThePreviousRun() throws Exception {
        confirm(book(SeatCategory.DECK));
        reporter.report();
        reporter.reset();
        SalesEventReporter.State afterReset = requireCheckpoint();

        sender.server.clearPosted();
        sender.attempts.clear();
        SalesEventReporter restarted = restartFrom(afterReset);
        restarted.report();

        assertEquals(List.of("SE0000001"), sender.attemptedIds());
        assertEquals(1, sender.server.postedSalesEvents().size());
        assertEquals("SOLD", sender.server.postedSalesEvents().get(0).type());
    }

    @Test
    void pendingCancellationKeepsItsIdAcrossRestart() throws Exception {
        book(SeatCategory.DECK);
        reporter.report();

        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));
        bookings.expireOverdueBookings();
        sender.failBeforeStore(new IntegrationException("server down", true));
        reporter.report();
        assertEquals(List.of("SE0000002"), ids(sender.lastAttempt()));
        assertEquals("CANCELLED", sender.lastAttempt().get(0).type());
        SalesEventReporter.State checkpoint = requireCheckpoint();

        sender.clearFailure();
        SalesEventReporter restarted = restartFrom(checkpoint);
        restarted.report();

        assertEquals(List.of("SE0000001", "SE0000002"), ids(sender.server.postedSalesEvents()));
        assertEquals(List.of("SOLD", "CANCELLED"),
                sender.server.postedSalesEvents().stream().map(SalesEvent::type).toList());
        assertEquals(List.of(List.of("SE0000001"), List.of("SE0000002"), List.of("SE0000002")),
                sender.attemptedIdBatches());
    }

    @Test
    void saveSalesStateRoundTripKeepsTheCheckpointUsable() throws Exception {
        confirm(book(SeatCategory.DECK));
        sender.failBeforeStore(new IntegrationException("server down", true));
        reporter.report();
        SalesEventReporter.State captured = requireCheckpoint();

        daos.saveSalesState(captured);
        JsonDAOFactory reopened = new JsonDAOFactory(storage);
        SalesEventReporter.State loaded = reopened.salesState().orElse(null);
        assertNotNull(loaded);

        sender.clearFailure();
        SalesEventReporter restarted = durableReporter(reopened, sender, lastCheckpoint, loaded);
        restarted.report();

        assertEquals(0, restarted.pending());
        assertEquals(List.of("SE0000001"), ids(sender.server.postedSalesEvents()));
        assertFalse(sender.attempts.isEmpty());
    }

    private SalesEventReporter restartFrom(SalesEventReporter.State checkpoint) {
        JsonDAOFactory reopened = new JsonDAOFactory(storage);
        bookings = lifecycle(reopened);
        daos = reopened;
        reporter = durableReporter(reopened, sender, lastCheckpoint, checkpoint);
        return reporter;
    }

    private SalesEventReporter.State requireCheckpoint() {
        SalesEventReporter.State checkpoint = lastCheckpoint.get();
        if (checkpoint == null) {
            checkpoint = daos.salesState().orElse(null);
        }
        assertNotNull(checkpoint, "report() must persist SalesEventReporter.State before a restart");
        return checkpoint;
    }

    private static SalesEventReporter durableReporter(JsonDAOFactory daos, RecordingSender sender,
            AtomicReference<SalesEventReporter.State> lastCheckpoint, SalesEventReporter.State restored) {
        return new SalesEventReporter(daos.getBookingDAO(), sender, SalesEvent.Channel.WEB, restored, state -> {
            lastCheckpoint.set(state);
            daos.saveSalesState(state);
        });
    }

    private static JsonDAOFactory seed(Path folder) {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        Route route = ServiceFixtures.route();
        Ship ship = route.getDefaultShip();
        daos.getPortDAO().save(route.getDeparturePort().getPortCode(), route.getDeparturePort());
        daos.getPortDAO().save(route.getArrivalPort().getPortCode(), route.getArrivalPort());
        daos.getShipDAO().save(ship.getShipId(), ship);
        daos.getRouteDAO().save(route.getRouteCode(), route);
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9), ship);
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("maria", new Customer("maria", "x", "Μαρία", null, null, null, null));
        return daos;
    }

    private static BookingLifecycleService lifecycle(JsonDAOFactory daos) {
        return new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(), new StandardRefundPolicy());
    }

    private PendingBooking book(SeatCategory seat) throws Exception {
        return book(bookings, seat);
    }

    private static PendingBooking book(BookingLifecycleService bookings, SeatCategory seat) throws Exception {
        return bookings.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                "maria", List.of(ServiceFixtures.adult("Επιβάτης", seat)), List.of(), null));
    }

    private void confirm(PendingBooking pending) throws Exception {
        confirm(bookings, pending);
    }

    private static void confirm(BookingLifecycleService bookings, PendingBooking pending) throws Exception {
        bookings.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
    }

    private static List<String> ids(List<SalesEvent> events) {
        return events.stream().map(SalesEvent::eventId).toList();
    }

    /** Καταγράφει κάθε προσπάθεια και προσομοιώνει αποτυχία πριν την αποθήκευση ή χαμένη απάντηση. */
    private static final class RecordingSender implements SalesEventSender {
        private final FakeSalesEventSender server = new FakeSalesEventSender();
        private final List<List<SalesEvent>> attempts = new ArrayList<>();
        private IntegrationException failureBeforeStore;
        private boolean loseNextResponse;
        private SalesEventsReport lastReport;

        @Override
        public ResultsReport postResults(List<AgencyRequestResult> results) {
            throw new AssertionError("Unexpected agency result submission");
        }

        @Override
        public SalesEventsReport postSalesEvents(List<SalesEvent> events) throws IntegrationException {
            List<SalesEvent> batch = List.copyOf(events);
            attempts.add(batch);
            if (failureBeforeStore != null) {
                throw failureBeforeStore;
            }
            lastReport = server.postSalesEvents(batch);
            if (loseNextResponse) {
                loseNextResponse = false;
                throw new IntegrationException("response lost", true);
            }
            return lastReport;
        }

        void failBeforeStore(IntegrationException failure) {
            this.failureBeforeStore = failure;
        }

        void clearFailure() {
            this.failureBeforeStore = null;
        }

        void loseNextResponse() {
            this.loseNextResponse = true;
        }

        List<SalesEvent> lastAttempt() {
            return attempts.get(attempts.size() - 1);
        }

        List<String> attemptedIds() {
            return ids(lastAttempt());
        }

        List<List<String>> attemptedIdBatches() {
            return attempts.stream().map(SalesEventReporterRestartTest::ids).toList();
        }

        SalesEventsReport lastReport() {
            return lastReport;
        }
    }
}
