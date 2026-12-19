package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;

import java.math.BigDecimal;

/**
 * Strategy: πώς υπολογίζεται το ποσό της έκπτωσης πάνω σε έναν ναύλο.
 *
 * Πρόβλημα που λύνει: μια έκπτωση είναι είτε ποσοστό είτε σταθερό ποσό.
 * Αντί να ρωτά ο κώδικας τιμολόγησης «τι τύπος είναι;» με if/switch,
 * ζητά από την κατάλληλη πολιτική «πόση έκπτωση δίνεις στον ναύλο;».
 * Νέος τρόπος έκπτωσης = νέα κλάση, χωρίς αλλαγή στον υπάρχοντα κώδικα.
 */
public interface DiscountPolicy {

    /**
     * Το ποσό της έκπτωσης πάνω στο δοσμένο ποσό. Ποτέ αρνητικό και ποτέ μεγαλύτερο από αυτό.
     *
     * Το ποσό είναι ο ναύλος του εισιτηρίου για τις εκπτώσεις κατηγορίας, και το σύνολο της
     * κράτησης για ένα promo code σταθερού ποσού. Το promo εφαρμόζεται ΜΙΑ φορά στην κράτηση,
     * όχι σε κάθε εισιτήριο, αλλιώς θα δινόταν πολλές φορές.
     */
    BigDecimal discountFor(BigDecimal fare);

    /** Διαλέγει την πολιτική που ταιριάζει στον κανόνα έκπτωσης (το «συμφραζόμενο» της Strategy). */
    static DiscountPolicy of(DiscountRule rule) {
        if (rule.getDiscountType() == DiscountType.PROMO_FIXED_AMOUNT) {
            return new FixedAmountDiscount(rule.getFixedAmount());
        }
        return new PercentageDiscount(rule.getPercentage());
    }
}
