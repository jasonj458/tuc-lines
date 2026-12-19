package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.simulation.SystemClock;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Builder: συναρμολογεί μια κράτηση βήμα βήμα.
 *
 * Πρόβλημα που λύνει: μια κράτηση έχει πολλά, κυρίως προαιρετικά στοιχεία (πολλοί επιβάτες,
 * οχήματα με οδηγό, promo code) και τη φτιάχνουν δύο διαφορετικοί «πελάτες»: ο ιδιώτης και το
 * πρακτορείο. Ένας constructor με δέκα ορίσματα θα ήταν δυσανάγνωστος. Εδώ ο καλών δίνει ό,τι
 * χρειάζεται με αλυσίδα κλήσεων (forTrip(...).addPassenger(...)) και καλεί build().
 *
 * Τα κοινά βήματα είναι εδώ. Οι υποκλάσεις (CustomerBookingBuilder, AgencyBookingBuilder)
 * προσθέτουν μόνο ό,τι αφορά τον κάτοχο της κράτησης.
 *
 * Η τιμολόγηση (ναύλοι, εκπτώσεις) γίνεται μετά, από το service τιμολόγησης: τα εισιτήρια
 * που φτιάχνει ο builder ξεκινούν με μηδενικά ποσά.
 */
public abstract class BookingBuilder {

    /** Λεπτά κράτησης πριν λήξει μια PENDING κράτηση (reservationHoldMinutes του SystemConfig). */
    public static final int DEFAULT_HOLD_MINUTES = 5;

    private String bookingCode;
    private Trip trip;
    private final List<PassengerData> passengers = new ArrayList<>();
    private final List<VehicleData> vehicles = new ArrayList<>();
    private DiscountRule promoCode;
    private int holdMinutes = DEFAULT_HOLD_MINUTES;

    public BookingBuilder withBookingCode(String bookingCode) {
        this.bookingCode = bookingCode;
        return this;
    }

    public BookingBuilder forTrip(Trip trip) {
        this.trip = trip;
        return this;
    }

    public BookingBuilder addPassenger(PassengerData passenger) {
        passengers.add(Objects.requireNonNull(passenger, "passenger"));
        return this;
    }

    public BookingBuilder addVehicle(VehicleData vehicle) {
        vehicles.add(Objects.requireNonNull(vehicle, "vehicle"));
        return this;
    }

    public BookingBuilder withPromoCode(DiscountRule promoCode) {
        this.promoCode = promoCode;
        return this;
    }

    public BookingBuilder withHoldMinutes(int holdMinutes) {
        if (holdMinutes <= 0) {
            throw new IllegalArgumentException("holdMinutes must be positive");
        }
        this.holdMinutes = holdMinutes;
        return this;
    }

    /**
     * Φτιάχνει την κράτηση: ελέγχει τα κοινά στοιχεία, δημιουργεί τα εισιτήρια και τη δένει
     * με τον κάτοχό της. Δεν επιτρέπει μισοτελειωμένη κράτηση.
     *
     * @throws IllegalStateException αν λείπει κάτι υποχρεωτικό (κωδικός, δρομολόγιο, επιβάτης, κάτοχος)
     *                               ή ένα όχημα δεν έχει οδηγό ανάμεσα στους επιβάτες
     */
    public final Booking build() {
        requireCommonParts();
        requireOwnerParts();                    // βήμα της υποκλάσης

        LocalDateTime now = SystemClock.getInstance().now();
        Booking booking = new Booking(bookingCode, trip, now, now.plusMinutes(holdMinutes));
        booking.setPromoCode(promoCode);

        // Πρώτα οι επιβάτες (το όχημα χρειάζεται τον οδηγό του μέσα στην κράτηση), μετά τα οχήματα.
        Map<String, PassengerTicket> byDocument = new HashMap<>();
        int number = 1;
        for (PassengerData p : passengers) {
            PassengerTicket ticket = new PassengerTicket(bookingCode + "-" + number++, p.fullName(),
                    p.idDocument(), p.category(), p.seatCategory());
            booking.addTicket(ticket);
            byDocument.put(p.idDocument(), ticket);
        }
        for (VehicleData v : vehicles) {
            booking.addTicket(new VehicleTicket(bookingCode + "-" + number++, v.licensePlate(), v.category(),
                    byDocument.get(v.driverIdDocument())));
        }

        attachToOwner(booking);                 // βήμα της υποκλάσης
        return booking;
    }

    private void requireCommonParts() {
        if (bookingCode == null || bookingCode.isBlank()) {
            throw new IllegalStateException("the booking needs a booking code");
        }
        if (trip == null) {
            throw new IllegalStateException("the booking needs a trip");
        }
        if (passengers.isEmpty()) {
            throw new IllegalStateException("the booking needs at least one passenger");
        }
        for (VehicleData v : vehicles) {
            boolean driverIsPassenger = passengers.stream().anyMatch(p -> p.idDocument().equals(v.driverIdDocument()));
            if (!driverIsPassenger) {
                throw new IllegalStateException("the driver of vehicle " + v.licensePlate() + " is not a passenger");
            }
        }
    }

    /** Ελέγχει ότι δόθηκαν τα στοιχεία του κατόχου. Πετά IllegalStateException αν λείπουν. */
    protected abstract void requireOwnerParts();

    /** Δένει την έτοιμη κράτηση με τον κάτοχό της (πελάτη ή πρακτορείο). */
    protected abstract void attachToOwner(Booking booking);
}
