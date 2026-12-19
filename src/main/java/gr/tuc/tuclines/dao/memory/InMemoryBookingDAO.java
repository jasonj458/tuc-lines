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
        if (!containsInstance(booking)) {
            detach(booking);
        }
    }

    @Override
    public synchronized void save(String bookingCode, Booking booking) {
        Booking existing = findById(bookingCode).orElse(null);
        super.save(bookingCode, booking);
        if (existing != null && existing != booking && !containsInstance(existing)) {
            detach(existing);
        }
    }

    private boolean containsInstance(Booking booking) {
        for (Booking stored : findAll()) {
            if (stored == booking) {
                return true;
            }
        }
        return false;
    }

    private static void detach(Booking booking) {
        synchronized (gr.tuc.tuclines.model.users.UserAssociations.LOCK) {
            gr.tuc.tuclines.model.users.Customer customer = booking.getCustomer();
            if (customer != null) {
                customer.detachBooking(booking);
                booking.assignCustomer(null);
                return;
            }
            gr.tuc.tuclines.model.users.Agency agency = booking.getAgency();
            if (agency != null) {
                agency.detachBooking(booking);
                booking.assignAgency(null);
            }
        }
    }
}
