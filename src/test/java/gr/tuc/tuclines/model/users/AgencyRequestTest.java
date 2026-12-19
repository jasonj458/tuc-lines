package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingFixtures;

class AgencyRequestTest {

    private static Agency agency(String code) {
        return new Agency(code, null, null, null, null, null, new AgencyWallet(null, null));
    }

    private static AgencyRequest request(String id) {
        return new AgencyRequest(id, AgencyRequestType.BOOK, new BigDecimal("1.5"),
                LocalDateTime.of(2027, 7, 5, 0, 30), AgencyRequestStatus.RECEIVED);
    }

    private static void runTogether(Runnable first, Runnable second) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread firstThread = concurrent(ready, start, first, failure);
        Thread secondThread = concurrent(ready, start, second, failure);
        firstThread.start();
        secondThread.start();
        ready.await();
        start.countDown();
        firstThread.join();
        secondThread.join();

        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    private static Thread concurrent(CountDownLatch ready, CountDownLatch start, Runnable action,
            AtomicReference<Throwable> failure) {
        Thread thread = new Thread(() -> {
            try {
                ready.countDown();
                start.await();
                action.run();
            } catch (Throwable throwable) {
                failure.compareAndSet(null, throwable);
            }
        });
        thread.setDaemon(true);
        return thread;
    }

    @Test
    void requestFieldsMatchDiagram() {
        LocalDateTime received = LocalDateTime.of(2027, 7, 5, 0, 30);
        AgencyRequest request = request("Q1");

        assertEquals("Q1", request.getRequestId());
        assertEquals(AgencyRequestType.BOOK, request.getRequestType());
        assertEquals(new BigDecimal("1.5"), request.getPriorityScore());
        assertEquals(received, request.getReceivedAt());
        assertEquals(AgencyRequestStatus.RECEIVED, request.getStatus());

        request.setRequestType(AgencyRequestType.ISSUE);
        request.setPriorityScore(new BigDecimal("2.5"));
        request.setReceivedAt(received.plusMinutes(1));
        request.setStatus(AgencyRequestStatus.ACCEPTED);

        assertEquals(AgencyRequestType.ISSUE, request.getRequestType());
        assertEquals(new BigDecimal("2.5"), request.getPriorityScore());
        assertEquals(received.plusMinutes(1), request.getReceivedAt());
        assertEquals(AgencyRequestStatus.ACCEPTED, request.getStatus());
    }

    @Test
    void requestRequiresId() {
        assertThrows(NullPointerException.class,
                () -> new AgencyRequest(null, null, null, null, null));
    }

    @Test
    void equalityUsesRequestId() {
        assertEquals(request("Q1"), request("Q1"));
        assertEquals(request("Q1").hashCode(), request("Q1").hashCode());
        assertNotEquals(request("Q1"), request("Q2"));
    }

    @Test
    void agencyTracksRequestsAsBidirectionalAssociation() {
        Agency agency = agency("AG-1");
        AgencyRequest request = request("Q1");

        agency.addRequest(request);
        agency.addRequest(request);

        assertEquals(List.of(request), agency.getRequests());
        assertSame(agency, request.getAgency());

        agency.removeRequest(request);
        assertEquals(List.of(), agency.getRequests());
        assertNull(request.getAgency());
    }

    @Test
    void requestCannotBelongToTwoAgencies() {
        Agency first = agency("AG-1");
        Agency second = agency("AG-2");
        AgencyRequest request = request("Q1");
        first.addRequest(request);

        assertThrows(IllegalArgumentException.class, () -> second.addRequest(request));
        assertEquals(List.of(request), first.getRequests());
        assertEquals(List.of(), second.getRequests());
    }

    @Test
    void sameIdReplacementUpdatesBothSides() {
        Agency agency = agency("AG-1");
        AgencyRequest oldRequest = request("Q1");
        AgencyRequest newRequest = request("Q1");
        agency.addRequest(oldRequest);

        agency.addRequest(newRequest);

        assertEquals(List.of(newRequest), agency.getRequests());
        assertNull(oldRequest.getAgency());
        assertSame(agency, newRequest.getAgency());
    }

    @Test
    void moveToTransfersOwnershipAtomically() throws InterruptedException {
        Agency first = agency("AG-1");
        Agency second = agency("AG-2");
        Agency third = agency("AG-3");
        AgencyRequest request = request("Q1");
        first.addRequest(request);

        runTogether(() -> request.moveTo(second), () -> request.moveTo(third));

        Agency registered = Stream.of(first, second, third)
                .filter(agency -> agency.getRequests().stream().anyMatch(item -> item == request))
                .findFirst().orElseThrow();
        assertTrue(registered == second || registered == third);
        assertSame(registered, request.getAgency());
        assertEquals(1, Stream.of(first, second, third)
                .filter(agency -> agency.getRequests().stream().anyMatch(item -> item == request))
                .count());
    }

    @Test
    void nullAndAbsentRequestsAreIgnoredOrRejected() {
        Agency agency = agency("AG-1");
        List<AgencyRequest> snapshot = agency.getRequests();

        assertThrows(NullPointerException.class, () -> agency.addRequest(null));
        assertDoesNotThrow(() -> agency.removeRequest(null));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(request("Q1")));

        agency.addRequest(request("Q1"));
        assertEquals(0, snapshot.size());
        assertEquals(1, agency.getRequests().size());
    }

    @Test
    void daoDeleteAndReplacementDetachAgencyRequests() {
        var dao = new gr.tuc.tuclines.dao.memory.InMemoryDAOFactory().getAgencyRequestDAO();
        Agency agency = agency("AG-1");
        AgencyRequest stored = request("Q1");
        agency.addRequest(stored);
        dao.save("Q1", stored);

        dao.delete("Q1");

        assertEquals(List.of(), agency.getRequests());
        assertNull(stored.getAgency());

        dao.save("Q1", stored);
        agency.addRequest(stored);
        AgencyRequest replacement = request("Q1");
        dao.save("Q1", replacement);

        assertEquals(List.of(), agency.getRequests());
        assertNull(stored.getAgency());
        assertEquals(List.of(stored), List.of(dao.findById("Q1").orElseThrow()));
    }

    @Test
    void bookingLinkCanChange() {
        AgencyRequest request = request("Q1");
        Booking first = BookingFixtures.booking("B1");
        Booking second = BookingFixtures.booking("B2");

        request.setBooking(first);
        assertSame(first, request.getBooking());

        request.setBooking(second);
        assertSame(second, request.getBooking());
    }

    @Test
    void bookingBelongsToExactlyOneOwnerAndCanMove() {
        Agency agency = agency("AG-1");
        Customer customer = new Customer("u1", null, null, null, null, null, null);
        Booking booking = BookingFixtures.booking("B1");

        customer.addBooking(booking);
        assertThrows(IllegalArgumentException.class, () -> agency.addBooking(booking));

        booking.moveTo(agency);
        assertEquals(List.of(), customer.getBookings());
        assertEquals(List.of(booking), agency.getBookings());
        assertNull(booking.getCustomer());
        assertSame(agency, booking.getAgency());

        booking.moveTo(customer);
        assertEquals(List.of(), agency.getBookings());
        assertEquals(List.of(booking), customer.getBookings());
        assertSame(customer, booking.getCustomer());
        assertNull(booking.getAgency());

        booking.moveTo(agency);
        assertThrows(IllegalArgumentException.class, () -> customer.addBooking(booking));
    }

    @Test
    void removingBookingClearsOwnershipAndNullIsIgnored() throws InterruptedException {
        Agency agency = agency("AG-1");
        Customer customer = new Customer("u1", null, null, null, null, null, null);
        Booking booking = BookingFixtures.booking("B1");
        agency.addBooking(booking);

        assertDoesNotThrow(() -> agency.removeBooking(null));
        assertDoesNotThrow(() -> customer.removeBooking(null));

        runTogether(() -> booking.moveTo(customer), () -> booking.moveTo(agency));
        Customer registeredCustomer = customer.getBookings().contains(booking) ? customer : null;
        Agency registeredAgency = agency.getBookings().contains(booking) ? agency : null;
        assertTrue(registeredCustomer != null ^ registeredAgency != null);

        if (registeredCustomer != null) {
            registeredCustomer.removeBooking(booking);
        } else {
            registeredAgency.removeBooking(booking);
        }
        assertNull(booking.getCustomer());
        assertNull(booking.getAgency());
    }
}
