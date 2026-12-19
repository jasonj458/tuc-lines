package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class UserValueTest {

    @Test
    void paymentMethodFieldsMatchDiagram() {
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);

        assertEquals(PaymentMethodType.CARD, card.getMethodType());
        assertEquals("**** 4242", card.getDetails());
        assertEquals(Boolean.TRUE, card.getIsDefault());

        card.setDetails("**** 1111");
        card.setIsDefault(Boolean.FALSE);

        assertEquals("**** 1111", card.getDetails());
        assertEquals(Boolean.FALSE, card.getIsDefault());
    }

    @Test
    void paymentMethodRequiresType() {
        assertThrows(NullPointerException.class, () -> new PaymentMethod(null, "x", Boolean.FALSE));
    }

    @Test
    void walletFieldsMatchDiagram() {
        AgencyWallet wallet = new AgencyWallet(new BigDecimal("100.00"), new BigDecimal("500.00"));

        assertEquals(new BigDecimal("100.00"), wallet.getCurrentDebt());
        assertEquals(new BigDecimal("500.00"), wallet.getCreditLimit());

        wallet.setCurrentDebt(new BigDecimal("250.00"));
        wallet.setCreditLimit(new BigDecimal("1000.00"));

        assertEquals(new BigDecimal("250.00"), wallet.getCurrentDebt());
        assertEquals(new BigDecimal("1000.00"), wallet.getCreditLimit());
    }

    @Test
    void walletAllowsOptionalAmounts() {
        AgencyWallet wallet = new AgencyWallet(null, null);

        assertNull(wallet.getCurrentDebt());
        assertNull(wallet.getCreditLimit());
    }

    @Test
    void enumsMatchDiagram() {
        assertEquals(2, PaymentMethodType.values().length);
        assertEquals(3, AgencyRequestStatus.values().length);
        assertEquals(4, AgencyRequestType.values().length);

        assertEquals(PaymentMethodType.CARD, PaymentMethodType.valueOf("CARD"));
        assertEquals(PaymentMethodType.IRIS, PaymentMethodType.valueOf("IRIS"));
        assertEquals(AgencyRequestType.BOOK, AgencyRequestType.valueOf("BOOK"));
        assertEquals(AgencyRequestStatus.RECEIVED, AgencyRequestStatus.valueOf("RECEIVED"));
    }
}
