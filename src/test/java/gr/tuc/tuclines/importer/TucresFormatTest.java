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

    @Test
    void parsesCountsTimesAndWeekdayMasks() {
        assertEquals(540, TucresFormat.count("540"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.count("-1"));
        assertEquals(java.time.LocalTime.of(7, 30), TucresFormat.time("0730"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.time("2500"));
        assertEquals("MON,WED,FRI,SUN", TucresFormat.weekdays("1010101"));
        assertEquals("TUE,THU,SAT", TucresFormat.weekdays("0101010"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.weekdays("0000000"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.weekdays("10101"));
    }

    @Test
    void impossibleDatesAndTimesAreRejectedNotAdjusted() {
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.date("31/02/2027"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.date("29/02/2027"));
        assertEquals(LocalDate.of(2028, 2, 29), TucresFormat.date("29/02/2028"));
        assertThrows(IllegalArgumentException.class, () -> TucresFormat.time("2400"));
    }
}
