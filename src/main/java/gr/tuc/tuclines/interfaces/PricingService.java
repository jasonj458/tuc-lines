package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;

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
     * Τρέχουσα τιμή του εισιτηρίου αφού αλλάξει κατηγορία.
     * Η υπηρεσία κράτησης τη συγκρίνει με την τιμή του εκδομένου εισιτηρίου.
     */
    default BigDecimal quoteCategoryPrice(PricingRequest request) throws BookingException {
        if (request == null || request.passengers().size() != 1 || !request.vehicles().isEmpty()) {
            throw invalidChangeQuote();
        }
        PassengerRequest expected = request.passengers().get(0);
        PriceQuote quote = quote(request);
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
