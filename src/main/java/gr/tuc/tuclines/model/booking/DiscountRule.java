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
        if (!(o instanceof DiscountRule)) return false;
        return ruleId.equals(((DiscountRule) o).ruleId);
    }

    @Override
    public int hashCode() {
        return ruleId.hashCode();
    }
}
