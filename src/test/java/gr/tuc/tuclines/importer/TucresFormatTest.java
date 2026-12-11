package gr.tuc.tuclines.importer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TucresFormatTest {

    @Test
    void splitsFieldsKeepingTrailingEmpties() {
        assertArrayEquals(new String[] {"PIR", "Πειραιάς", ""}, TucresFormat.fields("PIR;Πειραιάς;"));
    }

    @Test
    void parsesCommaDecimalsAndGreekDates() {
        assertEquals(new BigDecimal("12.50"), TucresFormat.decimal("12,50"));
        assertEquals(LocalDate.of(2027, 7, 6), TucresFormat.date("06/07/2027"));
    }

    @Test
    void parsesYesNoAndEof() {
        assertTrue(TucresFormat.yesNo("Ν"));
        assertFalse(TucresFormat.yesNo("Ο"));
        assertTrue(TucresFormat.isEof("#EOF "));
    }

    @Test
    void rejectsInvalidValues() {
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.decimal("12.50"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.date("2027-07-06"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.yesNo("N"));
    }
}
