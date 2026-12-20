package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.AgencyRequestResult.Status;
import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Accommodation;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Passenger;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Vehicle;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.VehicleCount;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.SettlementsFirstPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Αιτήματα πρακτορείων στο δρομολόγιο T1 (πλοίο: 3 κατάστρωμα, 2 καθίσματα, 1 δίκλινη, 1 αυτοκίνητο).
 * Τιμές: κατάστρωμα 40, δίκλινη 120 ανά καμπίνα, αυτοκίνητο 60, λιμενικά 2 ανά επιβάτη.
 * Το πρακτορείο AEGH έχει προμήθεια 8% και όριο πίστωσης 1000 €.
 */
class AgencyRequestServiceTest {

    private InMemoryDAOFactory daos;
    private TripInventoryService inventory;
    private AgencyRequestService service;
    private Agency agency;
    private Trip trip;
    private int nextId = 1;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        trip = daos.getTripDAO().findById("T1").orElseThrow();
        agency = new Agency("AEGH", "Αιγαίο", null, "AEGH", new BigDecimal("8.00"), true,
                new AgencyWallet(BigDecimal.ZERO, new BigDecimal("1000.00")));
        daos.getAgencyDAO().save("AEGH", agency);
        inventory = new TripInventoryService(daos.getTripDAO());
        service = new AgencyRequestService(daos, inventory, new TariffPricingService(daos.getTripDAO()),
                new StandardRefundPolicy(), new ArrivalOrderPolicy());
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    // ---------------- βοηθητικά: τα τέσσερα είδη αιτήματος ----------------

    /** 2 κατάστρωμα + 1 δίκλινη για 2 + 1 αυτοκίνητο. */
    private AgencyRequest reserve(String ref) {
        return request(AgencyRequestType.BOOK, new AgencyRequestDetails(ref, "T1",
                List.of(new Accommodation(SeatCategory.DECK, 2, 1), new Accommodation(SeatCategory.CABIN_2_BED, 1, 2)),
                List.of(new VehicleCount(VehicleCategory.CAR, 1)), 0, null, null, null, null, null, null, null));
    }

    /** Επιβάτες 1, 2 στο κατάστρωμα (ο 2 οδηγός), 3 και 4 στην καμπίνα 1. */
    private AgencyRequest issue(String ref) {
        return request(AgencyRequestType.ISSUE, new AgencyRequestDetails(ref, null, null, null, 0,
                List.of(passenger(1, 0, null), passenger(2, 0, null), passenger(3, 1, 1), passenger(4, 1, 1)),
                List.of(new Vehicle(1, VehicleCategory.CAR, "XNA-1234", 2)), null, null, null, null, null));
    }

    private AgencyRequest cancel(String ref, List<Integer> passengers, List<Integer> vehicles) {
        return request(AgencyRequestType.CANCEL, new AgencyRequestDetails(ref, null, null, null, 0, null, null,
                passengers, vehicles, null, null, null));
    }

    private AgencyRequest settlement(String amount) {
        return request(AgencyRequestType.SETTLEMENT, new AgencyRequestDetails(null, null, null, null, 0, null, null,
                null, null, new BigDecimal(amount), "TRF-1", null));
    }

    private static Passenger passenger(int index, Integer line, Integer cabin) {
        return new Passenger(index, "Επιβάτης " + index, LocalDate.of(1990, 1, 1), "ID" + index,
                PassengerCategory.ADULT, null, line, cabin);
    }

    private AgencyRequest request(AgencyRequestType type, AgencyRequestDetails details) {
        return request(agency, type, details);
    }

    /** Αίτημα του δοσμένου πρακτορείου ({@code null}: άγνωστος agencyCode). */
    private AgencyRequest request(Agency from, AgencyRequestType type, AgencyRequestDetails details) {
        AgencyRequest request = new AgencyRequest("Q" + nextId++, type, null, SystemClock.getInstance().now(),
                AgencyRequestStatus.RECEIVED);
        if (from != null) {
            from.addRequest(request);
        }
        request.setDetails(details);
        return request;
    }

    private AgencyRequestResult run(AgencyRequest request) {
        List<AgencyRequestResult> results = service.process(List.of(request));
        assertEquals(1, results.size());
        return results.get(0);
    }

    private Availability free() {
        try {
            return inventory.availability("T1");
        } catch (BookingException e) {
            throw new AssertionError(e);
        }
    }

    // ---------------- RESERVE και ISSUE ----------------

    @Test
    void reserveHoldsUnitsAndIssueChargesTheWalletWithCommission() {
        AgencyRequestResult reserved = run(reserve("AEGH-0001"));

        assertEquals(Status.ACCEPTED, reserved.status());
        assertEquals("AG0001", reserved.bookingCode());
        assertEquals(1, free().seats(SeatCategory.DECK));               // 3 − 2
        assertEquals(0, free().seats(SeatCategory.CABIN_2_BED));        // η καμπίνα μετρά μία μονάδα
        assertEquals(0, free().vehicles().get(VehicleCategory.CAR));

        AgencyRequestResult issued = run(issue("AEGH-0001"));

        // Ναύλοι 40 + 40 + 60 + 60 (καμπίνα 120 / 2) + 60 (αυτοκίνητο) = 260, λιμενικά 4 × 2 = 8,
        // προμήθεια 8% × 260 = 20,80, χωρίς τέλος υπηρεσίας: 260 + 8 − 20,80 = 247,20.
        assertEquals(Status.ACCEPTED, issued.status());
        assertEquals(new BigDecimal("247.20"), issued.netAmount());
        assertEquals(new BigDecimal("247.20"), agency.getWallet().getCurrentDebt());
        Booking booking = daos.getBookingDAO().findById("AG0001").orElseThrow();
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals(agency, booking.getAgency());
        assertEquals(new BigDecimal("42.00"), booking.getTickets().get(0).getFinalPrice());   // 40 + 2, χωρίς 1,50
        assertEquals(new BigDecimal("62.00"), booking.getTickets().get(2).getFinalPrice());   // μισή καμπίνα + 2
        assertEquals(AgencyRequestStatus.ACCEPTED,
                daos.getAgencyRequestDAO().findById("Q2").orElseThrow().getStatus());
    }

    @Test
    void reserveWithoutRoomOrForAnUnknownSailingIsRejected() {
        AgencyRequest tooMany = request(AgencyRequestType.BOOK, new AgencyRequestDetails("AEGH-0001", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 4, 1)), null, 0, null, null, null, null, null, null, null));
        AgencyRequest unknown = request(AgencyRequestType.BOOK, new AgencyRequestDetails("AEGH-0002", "T999",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 0, null, null, null, null, null, null, null));

        assertEquals(Status.REJECTED, run(tooMany).status());
        assertEquals(Status.REJECTED, run(unknown).status());
        assertEquals(3, free().seats(SeatCategory.DECK));               // τίποτα δεν δεσμεύτηκε
    }

    @Test
    void issueOverTheCreditLimitIsRejectedAndTheReservationStays() {
        agency.getWallet().setCreditLimit(new BigDecimal("100.00"));
        run(reserve("AEGH-0001"));

        AgencyRequestResult issued = run(issue("AEGH-0001"));

        assertEquals(Status.REJECTED, issued.status());
        assertEquals(BigDecimal.ZERO, agency.getWallet().getCurrentDebt());
        assertEquals(1, free().seats(SeatCategory.DECK));               // η δέσμευση κρατιέται για νέα προσπάθεια
    }

    @Test
    void issueWithoutReservationOrTwiceIsRejected() {
        assertEquals(Status.REJECTED, run(issue("AEGH-0009")).status());     // δεν υπάρχει RESERVE

        run(reserve("AEGH-0001"));
        assertEquals(Status.ACCEPTED, run(issue("AEGH-0001")).status());
        assertEquals(Status.REJECTED, run(issue("AEGH-0001")).status());     // ήδη εκδομένα
        assertEquals(new BigDecimal("247.20"), agency.getWallet().getCurrentDebt());   // μία χρέωση
    }

    @Test
    void reservationExpiresAfter24HoursAndFreesTheUnits() {
        run(reserve("AEGH-0001"));

        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusHours(25));

        assertEquals(3, free().seats(SeatCategory.DECK));
        AgencyRequestResult issued = run(issue("AEGH-0001"));
        assertEquals(Status.REJECTED, issued.status());
        assertEquals("Η δέσμευση έληξε", issued.reason());
    }

    @Test
    void passengersMustFitTheReservation() {
        run(reserve("AEGH-0001"));
        AgencyRequest crowdedCabin = request(AgencyRequestType.ISSUE, new AgencyRequestDetails("AEGH-0001", null,
                null, null, 0, List.of(passenger(1, 1, 1), passenger(2, 1, 1), passenger(3, 1, 1)), null,
                null, null, null, null, null));

        AgencyRequestResult result = run(crowdedCabin);

        assertEquals(Status.REJECTED, result.status());
        assertTrue(result.reason().contains("καμπίνα"));
    }

    // ---------------- CANCEL και SETTLEMENT ----------------

    @Test
    void cancellingOnePassengerOfACabinCancelsTheWholeCabin() {
        run(reserve("AEGH-0001"));
        run(issue("AEGH-0001"));

        AgencyRequestResult cancelled = run(cancel("AEGH-0001", List.of(3), null));

        // 4,5 μέρες πριν: 50% του ναύλου 60 = 30 + λιμενικά 2 = 32, μείον προμήθεια 8% × 30 = 2,40 → 29,60
        // ανά επιβάτη της καμπίνας, άρα πίστωση 59,20.
        assertEquals(Status.ACCEPTED, cancelled.status());
        assertEquals(new BigDecimal("-59.20"), cancelled.netAmount());
        assertEquals(new BigDecimal("188.00"), agency.getWallet().getCurrentDebt());
        assertEquals(1, free().seats(SeatCategory.CABIN_2_BED));         // η καμπίνα ξαναπουλιέται
        assertEquals(1, free().seats(SeatCategory.DECK));                // τα υπόλοιπα μένουν πουλημένα
    }

    @Test
    void driverCannotBeCancelledWithoutTheVehicle() {
        run(reserve("AEGH-0001"));
        run(issue("AEGH-0001"));

        assertEquals(Status.REJECTED, run(cancel("AEGH-0001", List.of(2), null)).status());
        assertEquals(Status.ACCEPTED, run(cancel("AEGH-0001", List.of(2), List.of(1))).status());
        assertEquals(1, free().vehicles().get(VehicleCategory.CAR));
    }

    @Test
    void cancellingBeforeIssueReleasesTheReservation() {
        run(reserve("AEGH-0001"));

        AgencyRequestResult cancelled = run(cancel("AEGH-0001", null, null));

        assertEquals(Status.ACCEPTED, cancelled.status());
        assertEquals(3, free().seats(SeatCategory.DECK));
        assertEquals(Status.REJECTED, run(issue("AEGH-0001")).status());
    }

    @Test
    void settlementReducesDebtAndOverpaymentStaysAsPrepayment() {
        run(reserve("AEGH-0001"));
        run(issue("AEGH-0001"));                                         // οφειλή 247,20

        AgencyRequestResult paid = run(settlement("300.00"));

        assertEquals(Status.ACCEPTED, paid.status());
        assertEquals(new BigDecimal("-52.80"), paid.walletBalance());     // προπληρωμή 52,80
        assertEquals(Status.REJECTED, run(settlement("0.00")).status());
    }

    @Test
    void tripCancellationCreditsTheWholeAmountAndFreesTheUnits() {
        run(reserve("AEGH-0001"));
        run(issue("AEGH-0001"));
        run(reserve("AEGH-0002"));                                       // δεν χωρά: απορρίπτεται
        trip.cancel("Απαγορευτικό");

        List<String> cancelled = service.tripCancelled(trip);

        assertEquals(List.of("AG0001"), cancelled);
        // Ό,τι χρεώθηκε επιστρέφει όλο: 247,20 → οφειλή 0.
        assertEquals(new BigDecimal("0.00"), agency.getWallet().getCurrentDebt());
        Booking booking = daos.getBookingDAO().findById("AG0001").orElseThrow();
        for (Ticket ticket : booking.getTickets()) {
            assertEquals("CANCELLED", ticket.getStatus().name());
        }
    }

    @Test
    void resetReleasesReservationsWithoutTicketsButKeepsIssuedOnes() {
        run(reserve("AEGH-0001"));                                       // εκδίδεται
        run(issue("AEGH-0001"));
        run(cancel("AEGH-0001", List.of(3), null));                      // ελευθερώνεται η καμπίνα
        AgencyRequest cabin = request(AgencyRequestType.BOOK, new AgencyRequestDetails("AEGH-0002", "T1",
                List.of(new Accommodation(SeatCategory.CABIN_2_BED, 1, 2)), null, 0, null, null, null, null, null,
                null, null));
        assertEquals(Status.ACCEPTED, run(cabin).status());              // δεσμεύεται χωρίς εισιτήρια
        assertEquals(0, free().seats(SeatCategory.CABIN_2_BED));

        service.reset();

        assertEquals(1, free().seats(SeatCategory.CABIN_2_BED));         // η δέσμευση ελευθερώθηκε
        assertEquals(1, free().seats(SeatCategory.DECK));                // τα εκδομένα μένουν πουλημένα
    }

    @Test
    void anUnexpectedFailureRejectsTheRequestInsteadOfStoppingTheRun() {
        AgencyRequest noType = request(null, reserve("AEGH-0001").getDetails());
        assertEquals(Status.REJECTED, run(noType).status());

        AgencyRequest badDriver = request(AgencyRequestType.ISSUE, new AgencyRequestDetails("AEGH-0001", null,
                null, null, 0, List.of(passenger(1, 0, null)), List.of(new Vehicle(1, VehicleCategory.CAR, "X-1", 7)),
                null, null, null, null, null));
        run(reserve("AEGH-0001"));
        AgencyRequestResult result = run(badDriver);
        assertEquals(Status.REJECTED, result.status());
        assertTrue(result.reason().contains("οδηγός 7"));
    }

    // ---------------- κανόνας 17 και πολιτικές σειράς ----------------

    @Test
    void sameRequestHasNoSecondEffectAndUnknownAgencyIsRejected() {
        AgencyRequest reserve = reserve("AEGH-0001");
        assertEquals(1, service.process(List.of(reserve)).size());
        assertEquals(List.of(), service.process(List.of(reserve)));          // ίδιο requestId: αγνοείται
        assertEquals(1, free().seats(SeatCategory.DECK));

        AgencyRequest stranger = request(null, AgencyRequestType.BOOK, reserve("X-1").getDetails());   // άγνωστος agencyCode
        assertEquals(Status.REJECTED, run(stranger).status());

        AgencyRequest broken = request(AgencyRequestType.ISSUE, AgencyRequestDetails.invalid("AEGH-0001", "Ελλιπές"));
        assertEquals("Ελλιπές", run(broken).reason());
    }

    @Test
    void anotherAgencyCannotTouchTheReservation() {
        run(reserve("AEGH-0001"));
        Agency other = new Agency("BLUE", "Μπλε", null, "BLUE", new BigDecimal("8.00"), true,
                new AgencyWallet(BigDecimal.ZERO, new BigDecimal("1000.00")));
        AgencyRequest foreign = request(other, AgencyRequestType.CANCEL, cancel("AEGH-0001", null, null).getDetails());

        assertEquals(Status.REJECTED, run(foreign).status());
        assertEquals(1, free().seats(SeatCategory.DECK));
    }

    @Test
    void priorityPolicyDecidesWhoGetsTheLastSeats() {
        // Δύο πρακτορεία ζητούν τις 3 θέσεις καταστρώματος. Με τη σειρά άφιξης κερδίζει το πρώτο.
        AgencyRequest first = deck("AEGH-0001", ServiceFixtures.NOW.minusMinutes(30));
        AgencyRequest second = deck("AEGH-0002", ServiceFixtures.NOW.minusMinutes(10));

        List<AgencyRequestResult> results = service.process(List.of(second, first));

        assertEquals(first.getRequestId(), results.get(0).requestId());
        assertEquals(Status.ACCEPTED, results.get(0).status());
        assertEquals(Status.REJECTED, results.get(1).status());
    }

    @Test
    void settlementsFirstPolicyFreesCreditBeforeIssuing() {
        agency.getWallet().setCurrentDebt(new BigDecimal("900.00"));       // διαθέσιμη πίστωση 100
        run(reserve("AEGH-0001"));
        AgencyRequest issue = issue("AEGH-0001");
        AgencyRequest pay = settlement("500.00");                           // έφτασε μετά το ISSUE
        service.setPriorityPolicy(new SettlementsFirstPolicy());

        List<AgencyRequestResult> results = service.process(List.of(issue, pay));

        assertEquals(pay.getRequestId(), results.get(0).requestId());
        assertEquals(Status.ACCEPTED, results.get(1).status());              // με την εξόφληση χωρά
    }

    // ---------------- διορθώσεις μετά το review ----------------

    @Test
    void theSameTicketTwiceInOneCancelIsRejectedAndCreditedOnlyOnce() {
        run(reserve("AEGH-0001"));
        run(issue("AEGH-0001"));

        assertEquals(Status.REJECTED, run(cancel("AEGH-0001", List.of(1, 1), null)).status());
        assertEquals(new BigDecimal("247.20"), agency.getWallet().getCurrentDebt());     // καμία πίστωση
    }

    @Test
    void requestsWithoutTimeOrTypeDoNotStopTheBatch() {
        AgencyRequest noTime = new AgencyRequest("NT", AgencyRequestType.BOOK, null, null, AgencyRequestStatus.RECEIVED);
        agency.addRequest(noTime);
        noTime.setDetails(reserve("AEGH-0009").getDetails());
        AgencyRequest noType = request((AgencyRequestType) null, reserve("AEGH-0008").getDetails());
        AgencyRequest normal = reserve("AEGH-0001");

        for (var policy : List.of(new ArrivalOrderPolicy(), new SettlementsFirstPolicy())) {
            service.reset();
            service.setPriorityPolicy(policy);
            List<AgencyRequestResult> results = service.process(List.of(noTime, noType, normal));
            assertEquals(3, results.size());
        }
    }

    @Test
    void settlementsFirstKeepsReserveBeforeIssueOfTheSameBooking() {
        service.setPriorityPolicy(new SettlementsFirstPolicy());
        AgencyRequest reserve = reserve("AEGH-0001");
        AgencyRequest issue = issue("AEGH-0001");
        issue.setReceivedAt(reserve.getReceivedAt().plusMinutes(5));

        List<AgencyRequestResult> results = service.process(List.of(issue, reserve));

        assertEquals(List.of(Status.ACCEPTED, Status.ACCEPTED), results.stream().map(AgencyRequestResult::status).toList());
    }

    @Test
    void aSeatlessInfantCannotBeLeftAlone() {
        AgencyRequest withInfant = request(AgencyRequestType.BOOK, new AgencyRequestDetails("AEGH-0001", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 1, null, null, null, null, null, null, null));
        run(withInfant);
        Passenger infant = new Passenger(2, "Βρέφος", LocalDate.of(2026, 6, 1), "B2", PassengerCategory.INFANT,
                null, null, null);
        run(request(AgencyRequestType.ISSUE, new AgencyRequestDetails("AEGH-0001", null, null, null, 0,
                List.of(passenger(1, 0, null), infant), null, null, null, null, null, null)));

        assertEquals(Status.REJECTED, run(cancel("AEGH-0001", List.of(1), null)).status());
        assertEquals(Status.ACCEPTED, run(cancel("AEGH-0001", List.of(1, 2), null)).status());
    }

    @Test
    void duplicateVehicleIndexAndImpossibleCabinsAreRejected() {
        run(reserve("AEGH-0001"));
        AgencyRequest twoCars = request(AgencyRequestType.ISSUE, new AgencyRequestDetails("AEGH-0001", null, null,
                null, 0, List.of(passenger(1, 0, null), passenger(2, 0, null)),
                List.of(new Vehicle(1, VehicleCategory.CAR, "A-1", 1), new Vehicle(1, VehicleCategory.CAR, "A-2", 2)),
                null, null, null, null, null));
        assertEquals(Status.REJECTED, run(twoCars).status());

        AgencyRequest crowded = request(AgencyRequestType.BOOK, new AgencyRequestDetails("AEGH-0002", "T1",
                List.of(new Accommodation(SeatCategory.CABIN_2_BED, 1, 3)), null, 0, null, null, null, null, null,
                null, null));
        assertEquals(Status.REJECTED, run(crowded).status());
    }

    @Test
    void anExpiredReservationCannotBeCancelledOrIssued() {
        run(reserve("AEGH-0001"));
        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusHours(25));

        AgencyRequestResult cancelled = run(cancel("AEGH-0001", null, null));

        assertEquals(Status.REJECTED, cancelled.status());
        assertEquals("Η δέσμευση έληξε", cancelled.reason());
        assertEquals(Status.REJECTED, run(issue("AEGH-0001")).status());          // δεν υπάρχει πια
    }

    private AgencyRequest deck(String ref, LocalDateTime receivedAt) {
        AgencyRequest request = new AgencyRequest("D-" + ref, AgencyRequestType.BOOK, null, receivedAt,
                AgencyRequestStatus.RECEIVED);
        agency.addRequest(request);
        request.setDetails(new AgencyRequestDetails(ref, "T1", List.of(new Accommodation(SeatCategory.DECK, 3, 1)),
                null, 0, null, null, null, null, null, null, null));
        return request;
    }
}
