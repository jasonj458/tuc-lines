package gr.tuc.tuclines.policy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class DiscountPolicyTest {

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Test
    void percentageTakesAShareOfTheFare() {
        assertEquals(bd("8.00"), new PercentageDiscount(bd("20")).discountFor(bd("40.00")));
        assertEquals(bd("3.33"), new PercentageDiscount(bd("10")).discountFor(bd("33.33")));   // στρογγυλοποίηση
    }

    @Test
    void fixedAmountNeverExceedsTheFare() {
        DiscountPolicy fiveEuro = new FixedAmountDiscount(bd("5"));
        assertEquals(bd("5"), fiveEuro.discountFor(bd("40.00")));
        assertEquals(bd("3.00"), fiveEuro.discountFor(bd("3.00")));
    }

    @Test
    void policyIsChosenFromTheRule() {
        DiscountRule student = new DiscountRule("R1", DiscountType.CATEGORY, bd("20"), null);
        DiscountRule promo = new DiscountRule("R2", DiscountType.PROMO_FIXED_AMOUNT, null, bd("5"));
        assertTrue(DiscountPolicy.of(student) instanceof PercentageDiscount);
        assertTrue(DiscountPolicy.of(promo) instanceof FixedAmountDiscount);
        assertEquals(bd("8.00"), DiscountPolicy.of(student).discountFor(bd("40.00")));
        assertEquals(bd("5"), DiscountPolicy.of(promo).discountFor(bd("40.00")));
    }

    @Test
    void policyFollowsTheDiscountTypeNotTheFilledFields() {
        // ποσοστιαίος κανόνας που έχει και fixedAmount: ισχύει το ποσοστό
        DiscountRule both = new DiscountRule("R3", DiscountType.CATEGORY, bd("20"), bd("5"));
        assertTrue(DiscountPolicy.of(both) instanceof PercentageDiscount);
    }

    @Test
    void percentageNeverExceedsTheFare() {
        assertEquals(bd("0.005"), new PercentageDiscount(bd("100")).discountFor(bd("0.005")));   // 0,01 μετά τη στρογγυλοποίηση, περιορισμένο στον ναύλο
    }

    @Test
    void invalidValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PercentageDiscount(bd("101")));
        assertThrows(IllegalArgumentException.class, () -> new FixedAmountDiscount(bd("-1")));
    }
}
