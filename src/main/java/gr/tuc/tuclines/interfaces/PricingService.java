package gr.tuc.tuclines.interfaces;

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
}
