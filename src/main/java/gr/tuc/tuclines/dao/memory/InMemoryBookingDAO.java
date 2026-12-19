package gr.tuc.tuclines.dao.memory;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.booking.Booking;

/** In-memory {@link BookingDAO}. */
final class InMemoryBookingDAO extends InMemoryDAO<Booking> implements BookingDAO {

    @Override
    public synchronized void delete(String bookingCode) {
        Booking booking = findById(bookingCode).orElse(null);
        if (booking == null) {
            return;
        }
        super.delete(bookingCode);
        detach(booking);
    }

    @Override
    public synchronized void save(String bookingCode, Booking booking) {
        Booking existing = findById(bookingCode).orElse(null);
        super.save(bookingCode, booking);
        if (existing != null && existing != booking) {
            detach(existing);
        }
    }

    private static void detach(Booking booking) {
        if (booking.getCustomer() != null) {
            booking.getCustomer().removeBooking(booking);
        } else if (booking.getAgency() != null) {
            booking.getAgency().removeBooking(booking);
        }
    }
}
