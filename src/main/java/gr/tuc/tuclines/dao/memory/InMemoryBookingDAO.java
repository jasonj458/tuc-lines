package gr.tuc.tuclines.dao.memory;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.model.booking.Booking;

/** In-memory {@link BookingDAO}. */
final class InMemoryBookingDAO extends InMemoryDAO<Booking> implements BookingDAO {
}
