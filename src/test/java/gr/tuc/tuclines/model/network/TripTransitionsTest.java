package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.simulation.SystemClock;

/** F2.5: οι μεταβάσεις του Trip.puml, οι έλεγχοι κατάστασης και ο Observer. */
class TripTransitionsTest {

    private static final LocalDateTime DEPARTURE = NetworkFixtures.DEPARTURE;      // 5/7/2027 21:00
    private static final SystemConfig CONFIG = new SystemConfig(5, 3, 30);         // check-in 3h πριν, κλείνει 30' πριν

    private final SystemClock clock = SystemClock.getInstance();
    private Trip trip;

    @BeforeEach
    void setUp() {
        clock.setTime(DEPARTURE.minusDays(1));
        trip = NetworkFixtures.trip(NetworkFixtures.route("R1"), "T1");
    }

    @AfterEach
    void resetClock() {
        clock.useRealTime();
    }

    private void at(LocalDateTime time) {
        clock.setTime(time);
    }

    @Test
    void normalLifeFromScheduledToCompleted() {
        trip.openCheckIn();
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());
        trip.closeCheckIn();
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());

        at(DEPARTURE.plusMinutes(5));
        trip.depart();
        assertEquals(TripStatus.DEPARTED, trip.getStatus());
        assertEquals(DEPARTURE.plusMinutes(5), trip.getActualDepartureTime());

        at(DEPARTURE.plusHours(9));
        trip.arrive();
        assertEquals(TripStatus.COMPLETED, trip.getStatus());
        assertEquals(DEPARTURE.plusHours(9), trip.getActualArrivalTime());
    }

    @Test
    void invalidTransitionsAreRejected() {
        assertThrows(IllegalStateException.class, trip::closeCheckIn);       // πρώτα άνοιγμα
        assertThrows(IllegalStateException.class, trip::depart);             // όχι χωρίς κλείσιμο check-in
        assertThrows(IllegalStateException.class, trip::arrive);
        trip.openCheckIn();
        assertThrows(IllegalStateException.class, trip::openCheckIn);        // δεύτερο άνοιγμα
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());           // η κατάσταση δεν άλλαξε
    }

    @Test
    void clockOpensAndClosesCheckIn() {
        at(DEPARTURE.minusHours(4));
        trip.refreshCheckIn(CONFIG);
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());

        at(DEPARTURE.minusHours(3));
        trip.refreshCheckIn(CONFIG);
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());

        at(DEPARTURE.minusMinutes(30));
        trip.refreshCheckIn(CONFIG);
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());
    }

    @Test
    void delayShiftsDepartureAndArrivalButKeepsTheOriginalTime() {
        trip.delay(DEPARTURE.plusHours(2));
        assertEquals(TripStatus.DELAYED, trip.getStatus());
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
        assertEquals(DEPARTURE.plusHours(11), trip.getArrivalDateTime());     // η διάρκεια μένει 9 ώρες
        assertEquals(DEPARTURE, trip.getOriginalDepartureDateTime());

        trip.delay(DEPARTURE.plusHours(3));                                   // μεγαλύτερη καθυστέρηση, πάλι DELAYED
        assertEquals(DEPARTURE.plusHours(3), trip.getDepartureDateTime());
    }

    @Test
    void delayAboveThreeHoursOrNotPositiveIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> trip.delay(DEPARTURE.plusHours(3).plusMinutes(1)));
        assertThrows(IllegalArgumentException.class, () -> trip.delay(DEPARTURE));
        assertThrows(IllegalArgumentException.class, () -> trip.delay(DEPARTURE.minusMinutes(5)));
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
    }

    @Test
    void restoreGoesBackToTheStatusOfTheCurrentTime() {
        trip.delay(DEPARTURE.plusHours(1));
        trip.restoreSchedule(CONFIG);                                         // τώρα: 1 μέρα πριν
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
        assertEquals(DEPARTURE, trip.getDepartureDateTime());
        assertEquals(DEPARTURE.plusHours(9), trip.getArrivalDateTime());

        trip.delay(DEPARTURE.plusHours(1));
        at(DEPARTURE.minusHours(2));
        trip.restoreSchedule(CONFIG);
        assertEquals(TripStatus.CHECK_IN_OPEN, trip.getStatus());

        trip.delay(DEPARTURE.plusHours(1));
        at(DEPARTURE.minusMinutes(10));
        trip.restoreSchedule(CONFIG);
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());

        assertThrows(IllegalStateException.class, () -> trip.restoreSchedule(CONFIG));   // δεν είναι DELAYED
    }

    @Test
    void delayedTripClosesCheckInByTheClock() {
        trip.delay(DEPARTURE.plusHours(1));
        at(DEPARTURE.plusMinutes(30));              // 30' πριν τη νέα αναχώρηση (22:00)
        trip.refreshCheckIn(CONFIG);
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());
    }

    @Test
    void cancelIsFinal() {
        trip.cancel("Κακοκαιρία");
        assertEquals(TripStatus.CANCELLED, trip.getStatus());
        assertEquals("Κακοκαιρία", trip.getCancellationReason());
        assertThrows(IllegalStateException.class, () -> trip.cancel("ξανά"));
        assertThrows(IllegalStateException.class, () -> trip.delay(DEPARTURE.plusHours(1)));
        assertThrows(IllegalStateException.class, trip::openCheckIn);
    }

    @Test
    void cancelNeedsAReasonAndIsNotAllowedAfterDeparture() {
        assertThrows(IllegalArgumentException.class, () -> trip.cancel(" "));
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());

        trip.openCheckIn();
        trip.closeCheckIn();
        trip.depart();
        assertThrows(IllegalStateException.class, () -> trip.cancel("αργά"));
    }

    @Test
    void listenersAreToldAboutEveryChangeUntilDetached() {
        List<String> seen = new ArrayList<>();
        var listener = (gr.tuc.tuclines.interfaces.TripStatusListener) (t, from, to) -> seen.add(from + ">" + to);
        trip.attach(listener);

        trip.openCheckIn();
        trip.delay(DEPARTURE.plusHours(1));
        trip.detach(listener);
        trip.cancel("Βλάβη");

        assertEquals(List.of("SCHEDULED>CHECK_IN_OPEN", "CHECK_IN_OPEN>DELAYED"), seen);
    }

    @Test
    void anotherDelayWhileDelayedChangesTheTimeButNotTheStatus() {
        List<String> seen = new ArrayList<>();
        trip.delay(DEPARTURE.plusHours(1));
        trip.attach((t, from, to) -> seen.add(from + ">" + to));

        trip.delay(DEPARTURE.plusHours(2));
        assertEquals(DEPARTURE.plusHours(2), trip.getDepartureDateTime());
        assertEquals(List.of(), seen);
    }
}
