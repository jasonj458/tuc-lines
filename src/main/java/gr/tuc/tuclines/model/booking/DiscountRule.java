package gr.tuc.tuclines.model.booking;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Κανόνας έκπτωσης (Σχ. 8.3): ποσοστό ή σταθερό ποσό.
 * Χρησιμοποιείται από επιβάτες (κατηγορία) και από κρατήσεις (promo code).
 */
public class DiscountRule {

    private final String ruleId;
    private final DiscountType discountType;
    private final BigDecimal percentage;     // [0..1]
    private final BigDecimal fixedAmount;    // [0..1]

    public DiscountRule(String ruleId, DiscountType discountType, BigDecimal percentage, BigDecimal fixedAmount) {
        this.ruleId = Objects.requireNonNull(ruleId, "ruleId is required");
        this.discountType = Objects.requireNonNull(discountType, "discountType is required");
        // Σταθερό ποσό: ≥ 0. Όλοι οι άλλοι τύποι ορίζονται με ποσοστό από 0 έως 100.
        if (discountType == DiscountType.PROMO_FIXED_AMOUNT) {
            Objects.requireNonNull(fixedAmount, "fixedAmount is required");
            if (fixedAmount.signum() < 0) {
                throw new IllegalArgumentException("fixedAmount must not be negative");
            }
        } else {
            Objects.requireNonNull(percentage, "percentage is required");
            if (percentage.signum() < 0 || percentage.compareTo(new BigDecimal("100")) > 0) {
                throw new IllegalArgumentException("percentage must be between 0 and 100");
            }
        }
        this.percentage = percentage;
        this.fixedAmount = fixedAmount;
    }

    public String getRuleId() { return ruleId; }
    public DiscountType getDiscountType() { return discountType; }
    public BigDecimal getPercentage() { return percentage; }
    public BigDecimal getFixedAmount() { return fixedAmount; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        return ruleId.equals(((DiscountRule) o).ruleId);
    }

    @Override
    public int hashCode() {
        return ruleId.hashCode();
    }
}
