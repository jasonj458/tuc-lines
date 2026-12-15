package gr.tuc.tuclines.controller;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

@Timeout(10)
class EdtListenersTest {

    private record Event(Object source, Object before, Object after, boolean onEdt) {}

    private static Trip trip(String code) {
        Route route = new Route("R1", null, null, null, null, null, Boolean.TRUE,
                new Port("PIR", null, null, null), new Port("HER", null, null, null),
                new Ship("S1", null, null));
        return new Trip(code, null, null, null, null, null, null, TripStatus.SCHEDULED, route,
                new Ship("S1", null, null));
    }

    private static void enqueueFromWorkerThenEdt(Runnable first, Runnable second) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var task = new FutureTask<Void>(first, null);
            new Thread(task).start();
            try {
                task.get(3, TimeUnit.SECONDS);
            } catch (Exception ex) {
                throw new AssertionError(ex);
            }
            second.run();
        });
        SwingUtilities.invokeAndWait(() -> {});
    }

    @Test
    void tripEventsReachEdtExactlyOnceInSubmissionOrder() throws Exception {
        var seen = new ArrayList<Event>();
        Trip trip = trip("T1");
        var listener = new EdtTripStatusListener((t, a, b) ->
                seen.add(new Event(t, a, b, SwingUtilities.isEventDispatchThread())));
        enqueueFromWorkerThenEdt(
                () -> listener.onTripStatusChanged(trip, TripStatus.SCHEDULED, TripStatus.DELAYED),
                () -> listener.onTripStatusChanged(trip, TripStatus.DELAYED, TripStatus.CANCELLED));
        assertEquals(List.of(new Event(trip, TripStatus.SCHEDULED, TripStatus.DELAYED, true),
                new Event(trip, TripStatus.DELAYED, TripStatus.CANCELLED, true)), seen);
    }

    @Test
    void bookingEventsReachEdtExactlyOnceInSubmissionOrder() throws Exception {
        var seen = new ArrayList<Event>();
        Booking booking = new Booking();
        var listener = new EdtBookingListener((b, a, c) ->
                seen.add(new Event(b, a, c, SwingUtilities.isEventDispatchThread())));
        enqueueFromWorkerThenEdt(
                () -> listener.onBookingStatusChanged(booking, BookingStatus.PENDING, BookingStatus.CONFIRMED),
                () -> listener.onBookingStatusChanged(booking, BookingStatus.CONFIRMED, BookingStatus.CANCELLED));
        assertEquals(List.of(new Event(booking, BookingStatus.PENDING, BookingStatus.CONFIRMED, true),
                new Event(booking, BookingStatus.CONFIRMED, BookingStatus.CANCELLED, true)), seen);
    }

    @Test
    void closedViewsIgnoreQueuedAndFutureCallbacks() throws Exception {
        var seen = new ArrayList<Object>();
        var trips = new EdtTripStatusListener((t, a, b) -> seen.add(t));
        var bookings = new EdtBookingListener((t, a, b) -> seen.add(t));
        Runnable send = () -> {
            trips.onTripStatusChanged(trip("T1"), TripStatus.SCHEDULED, TripStatus.DELAYED);
            bookings.onBookingStatusChanged(new Booking(), BookingStatus.PENDING, BookingStatus.EXPIRED);
        };
        enqueueFromWorkerThenEdt(send, () -> {
            trips.close();
            bookings.close();
            send.run();
        });
        assertTrue(seen.isEmpty());
    }

    @Test
    void rejectsMissingDelegates() {
        assertThrows(IllegalArgumentException.class, () -> new EdtBookingListener(null));
        assertThrows(IllegalArgumentException.class, () -> new EdtTripStatusListener(null));
    }
}
