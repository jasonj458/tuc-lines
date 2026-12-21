package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.integration.fake.FakeSalesEventSender;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.simulation.SystemClock;

/** Δήλωση πωλήσεων πελατών: SOLD στην κράτηση, CANCELLED στη λήξη ή ακύρωση, ασφαλής επανάληψη. */
class SalesEventReporterTest {

    private InMemoryDAOFactory daos;
    private BookingLifecycleService service;
    private FakeSalesEventSender sender;
    private SalesEventReporter reporter;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        daos = ServiceFixtures.daos();
        daos.getUserDAO().save("maria", new Customer("maria", "x", "Μαρία", null, null, null, null));
        service = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new ScriptedPaymentService(), new StandardRefundPolicy());
        sender = new FakeSalesEventSender();
        reporter = new SalesEventReporter(daos.getBookingDAO(), sender, SalesEvent.Channel.WEB);
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    private PendingBooking book(SeatCategory... seats) throws Exception {
        List<gr.tuc.tuclines.interfaces.PassengerRequest> people = new java.util.ArrayList<>();
        for (SeatCategory seat : seats) {
            people.add(ServiceFixtures.adult("Επιβάτης", seat));
        }
        return service.createBooking(new BookingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                "maria", people, List.of(), null));
    }

    @Test
    void aNewBookingIsDeclaredOnceWithUnitsPerAgencyCategory() throws Exception {
        book(SeatCategory.DECK, SeatCategory.DECK, SeatCategory.NUMBERED_SEAT);

        reporter.report();
        reporter.report();                                              // τίποτα νέο: δεν ξαναστέλνεται

        List<SalesEvent> posted = sender.postedSalesEvents();
        assertEquals(1, posted.size());
        assertEquals("SOLD", posted.get(0).type());
        assertEquals("T1", posted.get(0).sailingId());
        assertEquals(SalesEvent.Channel.WEB, posted.get(0).channel());
        assertTrue(posted.get(0).items().contains(new SalesItem("DECK", 2)));
        assertTrue(posted.get(0).items().contains(new SalesItem("SEAT", 1)));
    }

    @Test
    void anExpiredBookingIsDeclaredAsCancelled() throws Exception {
        book(SeatCategory.DECK);
        reporter.report();

        SystemClock.getInstance().setTime(ServiceFixtures.NOW.plusMinutes(6));
        service.expireOverdueBookings();
        reporter.report();

        List<SalesEvent> posted = sender.postedSalesEvents();
        assertEquals(List.of("SOLD", "CANCELLED"), posted.stream().map(SalesEvent::type).toList());
        assertEquals(List.of(new SalesItem("DECK", 1)), posted.get(1).items());
    }

    @Test
    void aFailedSendIsRetriedWithTheSameEventIds() throws Exception {
        book(SeatCategory.DECK);
        sender.failWith(new IntegrationException("server down", true));

        List<String> log = reporter.report();
        assertTrue(log.get(0).startsWith("Αποτυχία δήλωσης πωλήσεων (1 σε αναμονή)"));
        assertEquals(1, reporter.pending());

        sender.clearFailure();
        reporter.report();

        assertEquals(0, reporter.pending());
        assertEquals(List.of("SE0000001"), sender.postedSalesEvents().stream().map(SalesEvent::eventId).toList());
    }

    @Test
    void rejectedSailingIsNotRetriedWithOtherAcceptedEvents() throws Exception {
        book(SeatCategory.DECK);
        book(SeatCategory.NUMBERED_SEAT);
        var submissions = new java.util.ArrayList<List<SalesEvent>>();
        var selectiveSender = new gr.tuc.tuclines.interfaces.SalesEventSender() {
            @Override
            public gr.tuc.tuclines.interfaces.ResultsReport postResults(
                    List<gr.tuc.tuclines.interfaces.AgencyRequestResult> results) {
                throw new AssertionError("Unexpected agency result submission");
            }

            @Override
            public gr.tuc.tuclines.interfaces.SalesEventsReport postSalesEvents(List<SalesEvent> events) {
                submissions.add(events);
                return new gr.tuc.tuclines.interfaces.SalesEventsReport(1, List.of(),
                        List.of("SE0000001"));
            }
        };
        var localReporter = new SalesEventReporter(daos.getBookingDAO(), selectiveSender, SalesEvent.Channel.WEB);

        assertTrue(localReporter.report().stream().anyMatch(line -> line.contains("SE0000001")));
        localReporter.report();

        assertEquals(0, localReporter.pending());
        assertEquals(List.of(List.of("SE0000001", "SE0000002")),
                submissions.stream().map(events -> events.stream().map(SalesEvent::eventId).toList()).toList());
    }

    @Test
    void resetStartsTheDeclarationsOver() throws Exception {
        PendingBooking pending = book(SeatCategory.DECK);
        service.confirmBooking(pending.bookingCode(), new PaymentRequest(pending.bookingCode(),
                pending.quote().totalAmount(), PaymentMethodType.CARD));
        reporter.report();
        assertEquals(1, sender.postedSalesEvents().size());

        reporter.reset();                                               // νέα εκτέλεση: ο server ξεκίνησε από την αρχή
        sender.clearPosted();
        reporter.report();

        assertEquals(List.of("SE0000001"), sender.postedSalesEvents().stream().map(SalesEvent::eventId).toList());
    }
}
