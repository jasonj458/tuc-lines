package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyCommitIntent;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestDAO;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.AgencyRequestResult.Status;
import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.NotificationDAO;
import gr.tuc.tuclines.interfaces.PendingServiceCallDAO;
import gr.tuc.tuclines.interfaces.PortDAO;
import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Accommodation;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Passenger;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

class AgencyCrashRecoveryTest {

    @TempDir
    Path dir;

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void crashAfterIssueWalletBeforeRequestSaveRecoversOnce() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe probe = new Probe();
        service(new Wrap(json, probe)).process(List.of(reserve(agency, "Q1", "REF-1")));
        probe.crashAfterAgencySave.set(true);
        assertThrows(SimulatedCrash.class, () -> service(new Wrap(json, probe))
                .process(List.of(issueDeck(agency, "Q2", "REF-1"))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        AgencyRequestResult retry = service(reloaded).process(List.of(issueDeck(restored, "Q2", "REF-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(new BigDecimal("38.80"), restored.getWallet().getCurrentDebt());
        assertEquals(BookingStatus.CONFIRMED, reloaded.getBookingDAO().findById("AG0001").orElseThrow().getStatus());
    }

    @Test
    void crashAfterIssueBookingBeforeWalletChargesOnce() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe probe = new Probe();
        service(new Wrap(json, probe)).process(List.of(reserve(agency, "Q1", "REF-1")));
        probe.crashAfterAgencyBookingSave.set(true);
        assertThrows(SimulatedCrash.class, () -> service(new Wrap(json, probe))
                .process(List.of(issueDeck(agency, "Q2", "REF-1"))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        AgencyRequestResult retry = service(reloaded).process(List.of(issueDeck(restored, "Q2", "REF-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(new BigDecimal("38.80"), restored.getWallet().getCurrentDebt());
    }

    @Test
    void crashAfterSettlementWalletCreditsOnce() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        service(json).process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));

        JsonDAOFactory mid = new JsonDAOFactory(dir);
        Probe crash = new Probe();
        crash.crashAfterAgencySave.set(true);
        Agency midAgency = mid.getAgencyDAO().findById("AEGH").orElseThrow();
        assertThrows(SimulatedCrash.class,
                () -> service(new Wrap(mid, crash)).process(List.of(settlement(midAgency, "Q3", "100.00", "PAY-1"))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        AgencyRequestResult retry = service(reloaded)
                .process(List.of(settlement(restored, "Q3", "100.00", "PAY-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(new BigDecimal("-61.20"), restored.getWallet().getCurrentDebt());
    }

    @Test
    void crashAfterCancelTicketsStillCreditsWallet() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        service(json).process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));

        JsonDAOFactory mid = new JsonDAOFactory(dir);
        Probe crash = new Probe();
        crash.crashAfterAgencyBookingSave.set(true);
        Agency midAgency = mid.getAgencyDAO().findById("AEGH").orElseThrow();
        assertThrows(SimulatedCrash.class, () -> service(new Wrap(mid, crash)).process(List.of(
                req("Q3", midAgency, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-1", null, null, null, 0,
                        null, null, List.of(), List.of(), null, null, null)))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        Booking booking = reloaded.getBookingDAO().findById("AG0001").orElseThrow();
        AgencyRequestResult retry = service(reloaded).process(List.of(
                req("Q3", restored, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-1", null, null, null, 0,
                        null, null, List.of(), List.of(), null, null, null)))).get(0);
        assertEquals(TicketStatus.CANCELLED, booking.getTickets().get(0).getStatus());
        assertTrue(restored.getWallet().getCurrentDebt().compareTo(new BigDecimal("38.80")) < 0);
        assertEquals(Status.ACCEPTED, retry.status());
    }

    @Test
    void crashAfterCancelWalletDoesNotCreditTwice() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        service(json).process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));

        JsonDAOFactory mid = new JsonDAOFactory(dir);
        Probe crash = new Probe();
        crash.crashAfterAgencySave.set(true);
        Agency midAgency = mid.getAgencyDAO().findById("AEGH").orElseThrow();
        assertThrows(SimulatedCrash.class, () -> service(new Wrap(mid, crash)).process(List.of(
                req("Q3", midAgency, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-1", null, null, null, 0,
                        null, null, List.of(), List.of(), null, null, null)))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        BigDecimal debtAfterCrash = restored.getWallet().getCurrentDebt();
        AgencyRequestResult retry = service(reloaded).process(List.of(
                req("Q3", restored, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-1", null, null, null, 0,
                        null, null, List.of(), List.of(), null, null, null)))).get(0);
        assertEquals(debtAfterCrash, restored.getWallet().getCurrentDebt());
        assertEquals(Status.ACCEPTED, retry.status());
    }

    @Test
    void crashAfterReserveHoldRetriesSameId() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe crash = new Probe();
        crash.crashAfterHoldSave.set(true);
        assertThrows(SimulatedCrash.class,
                () -> service(new Wrap(json, crash)).process(List.of(reserve(agency, "Q1", "REF-1"))));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        Agency restored = reloaded.getAgencyDAO().findById("AEGH").orElseThrow();
        AgencyRequestResult retry = service(reloaded).process(List.of(reserve(restored, "Q1", "REF-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(1, reloaded.getBookingDAO().agencyHolds().size());
    }

    @Test
    void transientRequestSaveFailureAllowsSameIdRetry() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe probe = new Probe();
        AgencyRequestService service = service(new Wrap(json, probe));
        service.process(List.of(reserve(agency, "Q1", "REF-1")));
        probe.failNextRequestSave.set(true);
        assertThrows(RuntimeException.class, () -> service.process(List.of(issueDeck(agency, "Q2", "REF-1"))));
        AgencyRequestResult retry = service.process(List.of(issueDeck(agency, "Q2", "REF-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(new BigDecimal("38.80"), agency.getWallet().getCurrentDebt());
    }

    @Test
    void reserveSaveFailureAllowsSameIdRetry() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe probe = new Probe();
        AgencyRequestService service = service(new Wrap(json, probe));
        probe.failNextRequestSave.set(true);
        assertThrows(RuntimeException.class, () -> service.process(List.of(reserve(agency, "Q1", "REF-1"))));
        AgencyRequestResult retry = service.process(List.of(reserve(agency, "Q1", "REF-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(1, json.getBookingDAO().agencyHolds().size());
    }

    @Test
    void settlementSaveFailureDoesNotDoubleCredit() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        Probe probe = new Probe();
        AgencyRequestService service = service(new Wrap(json, probe));
        service.process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));
        probe.failNextRequestSave.set(true);
        assertThrows(RuntimeException.class,
                () -> service.process(List.of(settlement(agency, "Q3", "100.00", "PAY-1"))));
        AgencyRequestResult retry = service.process(List.of(settlement(agency, "Q3", "100.00", "PAY-1"))).get(0);
        assertEquals(Status.ACCEPTED, retry.status());
        assertEquals(new BigDecimal("-61.20"), agency.getWallet().getCurrentDebt());
    }

    @Test
    void tripCancelCrashAfterWalletDoesNotRepeatCredit() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        service(json).process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));

        JsonDAOFactory mid = new JsonDAOFactory(dir);
        Probe crash = new Probe();
        crash.crashAfterAgencySave.set(true);
        Trip trip = mid.getTripDAO().findById("T1").orElseThrow();
        trip.cancel("Απαγορευτικό");
        mid.getTripDAO().save("T1", trip);
        assertThrows(SimulatedCrash.class, () -> service(new Wrap(mid, crash)).tripCancelled(trip));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        AgencyRequestService after = service(reloaded);
        after.tripCancelled(reloaded.getTripDAO().findById("T1").orElseThrow());
        assertEquals(BookingStatus.CANCELLED, reloaded.getBookingDAO().findById("AG0001").orElseThrow().getStatus());
        assertEquals(0, reloaded.getAgencyDAO().findById("AEGH").orElseThrow()
                .getWallet().getCurrentDebt().compareTo(BigDecimal.ZERO));
    }

    @Test
    void noShowCrashAfterWalletDoesNotCreditTwice() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        service(json).process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));
        BigDecimal debtAfterIssue = json.getAgencyDAO().findById("AEGH").orElseThrow().getWallet().getCurrentDebt();

        JsonDAOFactory mid = new JsonDAOFactory(dir);
        Probe crash = new Probe();
        crash.crashAfterAgencySave.set(true);
        AgencyRequestService crashingAgency = service(new Wrap(mid, crash));
        BookingLifecycleService bookings = lifecycle(new Wrap(mid, crash), crashingAgency);
        Trip trip = mid.getTripDAO().findById("T1").orElseThrow();
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        trip.refreshCheckIn(new SystemConfig(5, 3, 30));
        trip.setStatus(TripStatus.CHECK_IN_CLOSED);
        mid.getTripDAO().save("T1", trip);
        assertThrows(SimulatedCrash.class, () -> bookings.synchronizeVoyageBookings(trip));

        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        BookingLifecycleService bookings2 = lifecycle(reloaded, service(reloaded));
        bookings2.synchronizeVoyageBookings(reloaded.getTripDAO().findById("T1").orElseThrow());
        assertEquals(debtAfterIssue.subtract(ServiceFixtures.PORT_FEE),
                reloaded.getAgencyDAO().findById("AEGH").orElseThrow().getWallet().getCurrentDebt());
        assertEquals(TicketStatus.NO_SHOW, reloaded.getBookingDAO().findById("AG0001").orElseThrow()
                .getTickets().get(0).getStatus());
        var wallet = reloaded.getAgencyRequestDAO().walletHistory();
        assertEquals(2, wallet.size());
        assertEquals(1, wallet.stream().filter(movement -> "NO_SHOW".equals(movement.kind())).count());
        service(reloaded).reset();
        var afterReset = new JsonDAOFactory(dir).getAgencyRequestDAO().walletHistory();
        assertEquals(wallet, afterReset);
    }

    @Test
    void configurableCheckInCloseAllowsAgencyCancel() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory json = seed(dir);
        Agency agency = json.getAgencyDAO().findById("AEGH").orElseThrow();
        SystemConfig cfg = new SystemConfig(5, 3, 10);
        AgencyRequestService service = new AgencyRequestService(json, new TripInventoryService(json.getTripDAO(), cfg),
                new TariffPricingService(json.getTripDAO()), new StandardRefundPolicy(cfg), new ArrivalOrderPolicy());
        service.process(List.of(reserve(agency, "Q1", "REF-1"), issueDeck(agency, "Q2", "REF-1")));
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(20));
        Trip trip = json.getTripDAO().findById("T1").orElseThrow();
        trip.refreshCheckIn(cfg);
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());
        AgencyRequestResult cancel = service.process(List.of(
                req("Q3", agency, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-1", null, null, null, 0,
                        null, null, List.of(), List.of(), null, null, null)))).get(0);
        assertEquals(Status.ACCEPTED, cancel.status());
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());
    }

    @Test
    void replayingCancellationDoesNotDropAnotherAgencysReservationWithSameReference() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        var daos = seed(dir);
        var a = daos.getAgencyDAO().findById("AEGH").orElseThrow();
        var b = new Agency("B", "B", null, "B", new BigDecimal("8.00"), true,
                new AgencyWallet(BigDecimal.ZERO, new BigDecimal("1000.00")));
        daos.getAgencyDAO().save("B", b);
        var service = service(daos);
        var accepted = service.process(List.of(reserve(a, "Q-A", "SHARED"), reserve(b, "Q-B", "SHARED")));
        assertEquals(2, accepted.size());
        var holdA = daos.getBookingDAO().agencyHolds().stream()
                .filter(hold -> a.getAgencyCode().equals(hold.agencyCode())).findFirst().orElseThrow();
        assertEquals(2, daos.getBookingDAO().agencyHolds().size());
        var details = new AgencyRequestDetails("SHARED", null, null, null, 0, null,
                null, null, null, null, null, null);
        daos.getAgencyRequestDAO().saveIntent(new gr.tuc.tuclines.interfaces.AgencyCommitIntent(
                "Q-CANCEL", "CANCEL", "Q-CANCEL", a.getAgencyCode(), holdA.bookingCode(),
                "SHARED", BigDecimal.ZERO, BigDecimal.ZERO, null, "CANCEL", details,
                BigDecimal.ONE, ServiceFixtures.NOW, List.of()));
        var restarted = new JsonDAOFactory(dir);
        var newA = restarted.getAgencyDAO().findById("AEGH").orElseThrow();
        var result = service(restarted).process(List.of(req("Q-CANCEL", newA, AgencyRequestType.CANCEL, details)));
        assertEquals(1, result.size());
        assertEquals(AgencyRequestResult.Status.ACCEPTED, result.get(0).status());
        var surviving = restarted.getBookingDAO().agencyHolds().stream().map(BookingDAO.AgencyHold::agencyCode).toList();
        assertEquals(List.of("B"), surviving);
        var next = new JsonDAOFactory(dir);
        var otherAgency = next.getAgencyDAO().findById("B").orElseThrow();
        var issued = service(next).process(List.of(issueDeck(otherAgency, "Q-ISSUE-B", "SHARED")));
        assertEquals(AgencyRequestResult.Status.ACCEPTED, issued.get(0).status());
    }

    private static JsonDAOFactory seed(Path dir) {
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        daos.getPortDAO().save(route.getDeparturePort().getPortCode(), route.getDeparturePort());
        daos.getPortDAO().save(route.getArrivalPort().getPortCode(), route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save(route.getRouteCode(), route);
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9),
                route.getDefaultShip());
        daos.getTripDAO().save("T1", trip);
        daos.getAgencyDAO().save("AEGH", new Agency("AEGH", "AEGH", null, "AEGH", new BigDecimal("8.00"), true,
                new AgencyWallet(BigDecimal.ZERO, new BigDecimal("1000.00"))));
        return daos;
    }

    private static AgencyRequestService service(DAOFactory daos) {
        return new AgencyRequestService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new StandardRefundPolicy(), new ArrivalOrderPolicy());
    }

    private static BookingLifecycleService lifecycle(DAOFactory daos, AgencyRequestService agency) {
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        BookingLifecycleService bookings = new BookingLifecycleService(daos,
                new TripInventoryService(daos.getTripDAO(), cfg),
                new TariffPricingService(daos.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);
        bookings.setAgencyNoShowHandler(agency::creditNoShowPortFees);
        return bookings;
    }

    private static AgencyRequest reserve(Agency agency, String id, String ref) {
        return req(id, agency, AgencyRequestType.BOOK, new AgencyRequestDetails(ref, "T1",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 0, null, null, null, null, null, null, null));
    }

    private static AgencyRequest issueDeck(Agency agency, String id, String ref) {
        return req(id, agency, AgencyRequestType.ISSUE, new AgencyRequestDetails(ref, null, null, null, 0,
                List.of(adult(1)), null, null, null, null, null, null));
    }

    private static AgencyRequest settlement(Agency agency, String id, String amount, String payRef) {
        return req(id, agency, AgencyRequestType.SETTLEMENT, new AgencyRequestDetails(null, null, null, null, 0, null,
                null, null, null, new BigDecimal(amount), payRef, null));
    }

    private static Passenger adult(int index) {
        return new Passenger(index, "Επιβάτης " + index, LocalDate.of(1990, 1, 1), "ID" + index,
                PassengerCategory.ADULT, null, 0, null);
    }

    private static AgencyRequest req(String id, Agency agency, AgencyRequestType type, AgencyRequestDetails details) {
        AgencyRequest request = new AgencyRequest(id, type, BigDecimal.ONE, ServiceFixtures.NOW,
                AgencyRequestStatus.RECEIVED);
        agency.addRequest(request);
        request.setDetails(details);
        return request;
    }

    private static final class SimulatedCrash extends Error {
        SimulatedCrash(String where) {
            super(where);
        }
    }

    private static final class Probe {
        final AtomicBoolean failNextRequestSave = new AtomicBoolean();
        final AtomicBoolean crashAfterAgencySave = new AtomicBoolean();
        final AtomicBoolean crashAfterAgencyBookingSave = new AtomicBoolean();
        final AtomicBoolean crashAfterHoldSave = new AtomicBoolean();
    }

    private static final class Wrap extends DAOFactory {
        private final JsonDAOFactory inner;
        private final AgencyDAO agencies;
        private final BookingDAO bookings;
        private final AgencyRequestDAO requests;

        Wrap(JsonDAOFactory inner, Probe probe) {
            this.inner = inner;
            this.agencies = new AgencyDAO() {
                @Override
                public Optional<Agency> findById(String agencyCode) {
                    return inner.getAgencyDAO().findById(agencyCode);
                }

                @Override
                public List<Agency> findAll() {
                    return inner.getAgencyDAO().findAll();
                }

                @Override
                public void save(String agencyCode, Agency agency) {
                    inner.getAgencyDAO().save(agencyCode, agency);
                    if (probe.crashAfterAgencySave.get()) {
                        throw new SimulatedCrash("after agency/wallet save");
                    }
                }

                @Override
                public void delete(String agencyCode) {
                    inner.getAgencyDAO().delete(agencyCode);
                }
            };
            this.bookings = new BookingDAO() {
                @Override
                public Optional<Booking> findById(String bookingCode) {
                    return inner.getBookingDAO().findById(bookingCode);
                }

                @Override
                public List<Booking> findAll() {
                    return inner.getBookingDAO().findAll();
                }

                @Override
                public void save(String bookingCode, Booking booking) {
                    inner.getBookingDAO().save(bookingCode, booking);
                }

                @Override
                public void saveAgency(Booking booking, AgencyRecovery recovery) {
                    inner.getBookingDAO().saveAgency(booking, recovery);
                    if (probe.crashAfterAgencyBookingSave.get()) {
                        throw new SimulatedCrash("after agency booking save");
                    }
                }

                @Override
                public Optional<AgencyRecovery> agencyRecovery(String bookingCode) {
                    return inner.getBookingDAO().agencyRecovery(bookingCode);
                }

                @Override
                public List<AgencyHold> agencyHolds() {
                    return inner.getBookingDAO().agencyHolds();
                }

                @Override
                public void saveAgencyHold(AgencyHold hold) {
                    inner.getBookingDAO().saveAgencyHold(hold);
                    if (probe.crashAfterHoldSave.get()) {
                        throw new SimulatedCrash("after agency hold save");
                    }
                }

                @Override
                public void deleteAgencyHold(String bookingCode) {
                    inner.getBookingDAO().deleteAgencyHold(bookingCode);
                }

                @Override
                public void delete(String bookingCode) {
                    inner.getBookingDAO().delete(bookingCode);
                }
            };
            this.requests = new AgencyRequestDAO() {
                @Override
                public Optional<AgencyRequest> findById(String requestId) {
                    return inner.getAgencyRequestDAO().findById(requestId);
                }

                @Override
                public List<AgencyRequest> findAll() {
                    return inner.getAgencyRequestDAO().findAll();
                }

                @Override
                public void save(String requestId, AgencyRequest request) {
                    inner.getAgencyRequestDAO().save(requestId, request);
                }

                @Override
                public void saveWithResult(AgencyRequest request, AgencyRequestResult result, boolean posted) {
                    if (probe.failNextRequestSave.compareAndSet(true, false)) {
                        throw new IllegalStateException("injected request save failure");
                    }
                    inner.getAgencyRequestDAO().saveWithResult(request, result, posted);
                }

                @Override
                public List<AgencyRequestResult> pendingResults() {
                    return inner.getAgencyRequestDAO().pendingResults();
                }

                @Override
                public void markResultsPosted(Collection<String> requestIds) {
                    inner.getAgencyRequestDAO().markResultsPosted(requestIds);
                }

                @Override
                public void saveIntent(AgencyCommitIntent intent) {
                    inner.getAgencyRequestDAO().saveIntent(intent);
                }

                @Override
                public List<AgencyCommitIntent> intents() {
                    return inner.getAgencyRequestDAO().intents();
                }

                @Override
                public void deleteIntent(String intentId) {
                    inner.getAgencyRequestDAO().deleteIntent(intentId);
                }

                @Override
                public Optional<BigDecimal> commitWalletBefore(String requestId) {
                    return inner.getAgencyRequestDAO().commitWalletBefore(requestId);
                }

                @Override
                public void delete(String requestId) {
                    inner.getAgencyRequestDAO().delete(requestId);
                }
            };
        }

        @Override
        public PortDAO getPortDAO() {
            return inner.getPortDAO();
        }

        @Override
        public ShipDAO getShipDAO() {
            return inner.getShipDAO();
        }

        @Override
        public RouteDAO getRouteDAO() {
            return inner.getRouteDAO();
        }

        @Override
        public TripDAO getTripDAO() {
            return inner.getTripDAO();
        }

        @Override
        public BookingDAO getBookingDAO() {
            return bookings;
        }

        @Override
        public UserDAO getUserDAO() {
            return inner.getUserDAO();
        }

        @Override
        public AgencyDAO getAgencyDAO() {
            return agencies;
        }

        @Override
        public AgencyRequestDAO getAgencyRequestDAO() {
            return requests;
        }

        @Override
        public NotificationDAO getNotificationDAO() {
            return inner.getNotificationDAO();
        }

        @Override
        public PendingServiceCallDAO getPendingServiceCallDAO() {
            return inner.getPendingServiceCallDAO();
        }
    }
}
