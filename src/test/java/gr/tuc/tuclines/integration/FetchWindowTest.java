package gr.tuc.tuclines.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class FetchWindowTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 6, 12, 0);

    @Test
    void sinceLastSuccessStartsThere() {
        FetchWindow w = FetchWindow.since(NOW.minusHours(3), NOW);
        assertEquals(NOW.minusHours(3), w.from());
        assertEquals(NOW, w.to());
    }

    @Test
    void firstFetchAndOldSuccessAreCappedAt336Hours() {
        assertEquals(NOW.minusHours(336), FetchWindow.since(null, NOW).from());
        assertEquals(NOW.minusHours(336), FetchWindow.since(NOW.minusDays(30), NOW).from());
    }

    @Test
    void windowIsOpenAtFromAndClosedAtTo() {
        FetchWindow w = new FetchWindow(NOW.minusHours(1), NOW);
        assertFalse(w.contains(NOW.minusHours(1)));
        assertTrue(w.contains(NOW));
    }

    @Test
    void rejectsEmptyOrTooLongWindows() {
        assertThrows(IllegalArgumentException.class, () -> new FetchWindow(NOW, NOW));
        assertThrows(IllegalArgumentException.class, () -> new FetchWindow(NOW.minusHours(337), NOW));
    }
}
