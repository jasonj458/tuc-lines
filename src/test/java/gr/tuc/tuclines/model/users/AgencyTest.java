package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class AgencyTest {

    @Test
    void agencyFieldsMatchDiagram() {
        AgencyWallet wallet = new AgencyWallet(new BigDecimal("10.00"), new BigDecimal("500.00"));
        Agency agency = new Agency("AG-1", "Acme", "123", "SVC-1", new BigDecimal("0.10"), Boolean.TRUE, wallet);

        assertEquals("AG-1", agency.getAgencyCode());
        assertEquals("Acme", agency.getName());
        assertEquals("123", agency.getTaxId());
        assertEquals("SVC-1", agency.getAgencyServiceCode());
        assertEquals(new BigDecimal("0.10"), agency.getCommissionRate());
        assertEquals(Boolean.TRUE, agency.getIsActive());
        assertSame(wallet, agency.getWallet());

        agency.setName("Acme 2");
        agency.setTaxId("999");
        agency.setAgencyServiceCode("SVC-2");
        agency.setCommissionRate(new BigDecimal("0.20"));
        agency.setIsActive(Boolean.FALSE);

        assertEquals("Acme 2", agency.getName());
        assertEquals("999", agency.getTaxId());
        assertEquals("SVC-2", agency.getAgencyServiceCode());
        assertEquals(new BigDecimal("0.20"), agency.getCommissionRate());
        assertEquals(Boolean.FALSE, agency.getIsActive());
    }

    @Test
    void requiredAgencyPartsAreRejectedWhenNull() {
        AgencyWallet wallet = new AgencyWallet(null, null);

        assertThrows(NullPointerException.class,
                () -> new Agency(null, "Acme", "123", "SVC-1", BigDecimal.ZERO, Boolean.TRUE, wallet));
        assertThrows(NullPointerException.class,
                () -> new Agency("AG-1", "Acme", "123", "SVC-1", BigDecimal.ZERO, Boolean.TRUE, null));
    }

    @Test
    void walletCannotBelongToTwoAgencies() {
        AgencyWallet wallet = new AgencyWallet(null, null);
        new Agency("AG-1", null, null, null, null, null, wallet);

        assertThrows(IllegalArgumentException.class,
                () -> new Agency("AG-2", null, null, null, null, null, wallet));
    }

    @Test
    void equalityUsesAgencyCode() {
        Agency first = new Agency("AG-1", "A", null, null, null, null, new AgencyWallet(null, null));
        Agency same = new Agency("AG-1", "B", null, null, null, null, new AgencyWallet(null, null));
        Agency other = new Agency("AG-2", "A", null, null, null, null, new AgencyWallet(null, null));

        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertNotEquals(first, other);
    }
}
