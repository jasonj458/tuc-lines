package gr.tuc.tuclines.service;

import java.util.List;
import java.util.function.BiConsumer;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

final class VoyageBookings {
    private VoyageBookings() { }

    static void update(BookingDAO bookings, Trip trip) {
        update(bookings, trip, (booking, noShows) -> { });
    }

    static void update(BookingDAO bookings, Trip trip, BiConsumer<Booking, List<Ticket>> onNoShow) {
        TripStatus status = trip.getStatus();
        if (status != TripStatus.CHECK_IN_CLOSED && status != TripStatus.DEPARTED && status != TripStatus.COMPLETED) {
            return;
        }
        for (var booking : bookings.findAll()) {
            if (!booking.getTrip().equals(trip)) {
                continue;
            }
            synchronized (booking) {
                if (booking.getStatus() != BookingStatus.CONFIRMED) {
                    continue;
                }
                List<Ticket> noShows = booking.boardingListFinalized();
                boolean changed = !noShows.isEmpty();
                if (changed) {
                    onNoShow.accept(booking, noShows);
                }
                if (status == TripStatus.COMPLETED) {
                    booking.tripCompleted();
                    changed = true;
                }
                if (changed) {
                    bookings.save(booking.getBookingCode(), booking);
                }
            }
        }
    }
}
