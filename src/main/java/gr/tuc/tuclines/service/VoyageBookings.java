package gr.tuc.tuclines.service;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

final class VoyageBookings {
    private VoyageBookings() { }

    static void update(BookingDAO bookings, Trip trip) {
        TripStatus status = trip.getStatus();
        if (status != TripStatus.DEPARTED && status != TripStatus.COMPLETED) {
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
                boolean changed = !booking.boardingListFinalized().isEmpty();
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
