package gr.tuc.tuclines.policy;

import gr.tuc.tuclines.model.booking.DiscountRule;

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

    /** Το ποσό της έκπτωσης για τον ναύλο. Ποτέ αρνητικό και ποτέ μεγαλύτερο από τον ναύλο. */
    BigDecimal discountFor(BigDecimal fare);

    /** Διαλέγει την πολιτική που ταιριάζει στον κανόνα έκπτωσης (το «συμφραζόμενο» της Strategy). */
    static DiscountPolicy of(DiscountRule rule) {
        if (rule.getFixedAmount() != null) {
            return new FixedAmountDiscount(rule.getFixedAmount());
        }
        return new PercentageDiscount(rule.getPercentage());
    }
}
