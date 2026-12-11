package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.util.List;

/**
 * Υπολογισμός τιμής ανά γραμμή, εποχή, κατηγορία θέσης, όχημα και έκπτωση.
 */
public interface PricingService {

    /**
     * Υπολογίζει την τιμή της κράτησης και την ώρα λήξης του κλειδώματος τιμής.
     *
     * @param request οι επιβάτες, τα οχήματα και το δρομολόγιο
     * @return η ανάλυση τιμής, ποτέ {@code null}
     * @throws BookingException αν το αίτημα είναι άκυρο ή κάποια έκπτωση δεν επιτρέπεται
     */
    PriceQuote quote(PricingRequest request) throws BookingException;

    /**
     * Διαφορά για αλλαγή κατηγορίας του ίδιου επιβάτη στο ίδιο δρομολόγιο.
     * Η προεπιλογή συγκρίνει δύο προσφορές ενός επιβάτη με τους ίδιους όρους.
     * Υλοποιήσεις με ειδική πολιτική για αλλαγές εισιτηρίων μπορούν να την ορίσουν εδώ.
     */
    default BigDecimal quoteCategoryDifference(PricingRequest current, PassengerRequest replacement)
            throws BookingException {
        if (current == null || replacement == null || current.passengers().size() != 1
                || !current.vehicles().isEmpty()) {
            throw invalidChangeQuote();
        }
        PassengerRequest passenger = current.passengers().get(0);
        var next = new PricingRequest(current.tripCode(), current.routeCode(), current.departureDate(),
                List.of(replacement), List.of(), current.promoCode());
        return passengerAmount(quote(next), replacement).subtract(passengerAmount(quote(current), passenger));
    }

    private static BigDecimal passengerAmount(PriceQuote quote, PassengerRequest expected)
            throws BookingException {
        if (quote == null || quote.passengers().size() != 1 || !quote.vehicles().isEmpty()) {
            throw invalidChangeQuote();
        }
        PriceQuote.PassengerPrice line = quote.passengers().get(0);
        if (!expected.fullName().equals(line.fullName()) || expected.seatCategory() != line.seatCategory()
                || quote.totalAmount().signum() < 0
                || quote.totalAmount().compareTo(line.finalPrice()) != 0
                || quote.totalAmount().stripTrailingZeros().scale() > 2) {
            throw invalidChangeQuote();
        }
        return quote.totalAmount();
    }

    private static BookingException invalidChangeQuote() {
        return new BookingException("Μη έγκυρη τιμή αλλαγής κατηγορίας.",
                BookingException.Reason.INVALID_REQUEST);
    }
}
