package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class TripCopyTest {

    private final Route route = NetworkFixtures.route("R1");
    private final Trip template = NetworkFixtures.trip(route, "T101");   // αναχώρηση 5/7/2027 21:00, διάρκεια 9 ώρες

    @Test
    void copyHasTheNewDateAndCodeAndTheSameTimeOfDay() {
        Trip copy = template.copyFor(LocalDate.of(2027, 7, 6));

        assertNotSame(template, copy);
        assertEquals("T101-20270706", copy.getTripCode());
        assertEquals(LocalDateTime.of(2027, 7, 6, 21, 0), copy.getDepartureDateTime());
        assertEquals(LocalDateTime.of(2027, 7, 7, 6, 0), copy.getArrivalDateTime());     // ίδια διάρκεια, περνά τα μεσάνυχτα
        assertEquals(copy.getDepartureDateTime(), copy.getOriginalDepartureDateTime());
    }

    @Test
    void copySharesTheRouteAndShipAndIsRegisteredOnTheRoute() {
        Trip copy = template.copyFor(LocalDate.of(2027, 7, 6));
        assertSame(route, copy.getRoute());
        assertSame(template.getShip(), copy.getShip());
        assertTrue(route.getTrips().contains(copy));
        assertEquals(2, route.getTrips().size());
    }

    @Test
    void copyStartsCleanEvenIfTheTemplateWasDelayedOrCancelled() {
        template.reschedule(template.getDepartureDateTime().plusHours(2), template.getArrivalDateTime().plusHours(2));
        template.setStatus(TripStatus.CANCELLED);
        template.setCancellationReason("storm");
        template.setActualDepartureTime(LocalDateTime.of(2027, 7, 5, 23, 0));      // το πρότυπο έχει πραγματικές ώρες και ειδοποίηση
        template.setActualArrivalTime(LocalDateTime.of(2027, 7, 6, 8, 0));
        template.addNotification(new Notification("N1", ChannelType.EMAIL, "delay", NotificationStatus.SENT));

        Trip copy = template.copyFor(LocalDate.of(2027, 7, 6));

        assertEquals(TripStatus.SCHEDULED, copy.getStatus());
        assertNull(copy.getCancellationReason());
        assertNull(copy.getActualDepartureTime());
        assertNull(copy.getActualArrivalTime());
        assertEquals(LocalDateTime.of(2027, 7, 6, 21, 0), copy.getDepartureDateTime());   // η αρχική ώρα, όχι η καθυστερημένη
        assertTrue(copy.getNotifications().isEmpty());
    }

    @Test
    void theSameDateTwiceIsRejected() {
        template.copyFor(LocalDate.of(2027, 7, 6));
        assertThrows(IllegalArgumentException.class, () -> template.copyFor(LocalDate.of(2027, 7, 6)));
    }
}
