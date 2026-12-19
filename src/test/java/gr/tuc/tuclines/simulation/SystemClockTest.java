package gr.tuc.tuclines.simulation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SystemClockTest {

    private final SystemClock clock = SystemClock.getInstance();

    // Το ρολόι είναι κοινό για όλα τα tests, οπότε κάθε test το επαναφέρει.
    @AfterEach
    void backToRealTime() {
        clock.useRealTime();
    }

    @Test
    void alwaysTheSameInstance() {
        assertSame(SystemClock.getInstance(), SystemClock.getInstance());
    }

    @Test
    void realTimeByDefault() {
        assertFalse(clock.isSimulated());
        // Το πραγματικό «τώρα» απέχει λίγα δευτερόλεπτα το πολύ από την ώρα του υπολογιστή (ανοχή και προς τις δύο κατευθύνσεις).
        long secondsApart = Math.abs(Duration.between(clock.now(), LocalDateTime.now()).getSeconds());
        assertTrue(secondsApart < 5);
    }

    @Test
    void simulatedTimeMovesOnlyWithAdvance() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 23, 8, 0);
        clock.setTime(start);
        assertTrue(clock.isSimulated());
        assertEquals(start, clock.now());

        clock.advanceHours(3);
        assertEquals(start.plusHours(3), clock.now());
    }

    @Test
    void asClockFollowsSimulatedTime() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 23, 8, 0);
        clock.setTime(start);
        clock.advanceHours(2);
        assertEquals(start.plusHours(2), LocalDateTime.now(clock.asClock()));
    }

    @Test
    void advanceNeedsSimulatedTime() {
        assertThrows(IllegalStateException.class, () -> clock.advanceHours(1));
    }

    @Test
    void rejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> clock.setTime(null));
        clock.setTime(LocalDateTime.of(2026, 12, 23, 8, 0));
        assertThrows(IllegalArgumentException.class, () -> clock.advanceHours(-1));
    }
}
