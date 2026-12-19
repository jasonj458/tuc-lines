package gr.tuc.tuclines.service;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.users.Customer;

/**
 * Ανάγνωση κρατήσεων και εισιτηρίων (UC-04) μόνο για τον πελάτη της ενεργής συνεδρίας.
 *
 * <p>Το όνομα του συνδεδεμένου χρήστη δίνεται από τη συνεδρία (π.χ. {@code session::username}),
 * ώστε ο πελάτης να μη μπορεί να ζητήσει δεδομένα άλλου.</p>
 */
public class BookingQueryServiceImpl implements BookingQueryService {

    private final Supplier<String> currentUsername;
    private final UserDAO users;
    private final BookingDAO bookings;

    public BookingQueryServiceImpl(Supplier<String> currentUsername, UserDAO users, BookingDAO bookings) {
        this.currentUsername = Objects.requireNonNull(currentUsername, "currentUsername");
        this.users = Objects.requireNonNull(users, "users");
        this.bookings = Objects.requireNonNull(bookings, "bookings");
    }

    /** Οι κρατήσεις του συνδεδεμένου πελάτη· κενή λίστα αν δεν υπάρχει συνεδρία πελάτη. */
    @Override
    public List<Booking> myBookings() {
        String username = currentUsername.get();
        if (username == null) {
            return List.of();
        }
        return users.findById(username)
                .filter(user -> user instanceof Customer)
                .map(user -> ((Customer) user).getBookings())
                .orElse(List.of());
    }

    /** Τα εισιτήρια της κράτησης, ή κενή λίστα αν δεν υπάρχει ή ανήκει σε άλλον (δεν αποκαλύπτουμε ποιο από τα δύο). */
    @Override
    public List<Ticket> myTickets(String bookingCode) {
        if (bookingCode == null) {
            return List.of();
        }
        return bookings.findById(bookingCode)
                // Ταυτότητα αντικειμένου (==), όχι equals: το equals της Booking συγκρίνει μόνο κωδικούς.
                .filter(booking -> myBookings().stream().anyMatch(mine -> mine == booking))
                .map(Booking::getTickets)
                .orElse(List.of());
    }
}
