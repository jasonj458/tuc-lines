package gr.tuc.tuclines.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Έκπτωση ως ποσοστό του ναύλου, π.χ. 20% στους φοιτητές. */
public class PercentageDiscount implements DiscountPolicy {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final BigDecimal percentage;    // από 0 έως 100

    public PercentageDiscount(BigDecimal percentage) {
        if (percentage.signum() < 0 || percentage.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("percentage must be between 0 and 100");
        }
        this.percentage = percentage;
    }

    @Override
    public BigDecimal discountFor(BigDecimal fare) {
        // Στρογγυλοποίηση στα λεπτά του ευρώ (2 δεκαδικά).
        BigDecimal discount = fare.multiply(percentage).divide(HUNDRED, 2, RoundingMode.HALF_UP);
        return discount.min(fare);      // η στρογγυλοποίηση δεν ξεπερνά ποτέ τον ναύλο
    }
}
