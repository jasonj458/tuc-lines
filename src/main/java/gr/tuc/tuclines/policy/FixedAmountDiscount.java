package gr.tuc.tuclines.policy;

import java.math.BigDecimal;

/** Έκπτωση με σταθερό ποσό, π.χ. promo code 5 €. Δεν ξεπερνά ποτέ τον ναύλο. */
public class FixedAmountDiscount implements DiscountPolicy {

    private final BigDecimal amount;

    public FixedAmountDiscount(BigDecimal amount) {
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
        this.amount = amount;
    }

    @Override
    public BigDecimal discountFor(BigDecimal fare) {
        return amount.min(fare);
    }
}
