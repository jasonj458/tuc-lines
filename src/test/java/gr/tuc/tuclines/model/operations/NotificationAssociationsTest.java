package gr.tuc.tuclines.model.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

/** F2.4: συσχετίσεις {@link Notification} με Customer/Agency (xor) και Trip. */
class NotificationAssociationsTest {

    private static final LocalDateTime T = LocalDateTime.of(2027, 7, 6, 14, 0);

    private static Customer customer() {
        return new Customer("u", "p", "Full Name", "e@x", "123", "billing", ChannelType.EMAIL);
    }

    private static Agency agency() {
        return new Agency("A1", "Agency", "tax", "srv", BigDecimal.ONE, true,
                new AgencyWallet(BigDecimal.ZERO, BigDecimal.TEN));
    }

    private static Notification notification(String id) {
        return new Notification(id, ChannelType.EMAIL, "message", NotificationStatus.PENDING);
    }

    private static Trip trip() {
        Route route = NetworkFixtures.bareRoute("R1", NetworkFixtures.ship("S1"));
        return NetworkFixtures.trip(route, "T1", T);
    }

    @Test
    void recipientIsExclusive() {
        Customer c = customer();
        Agency a = agency();
        Notification n = notification("N1");

        c.addNotification(n);
        assertSame(c, n.getCustomer());
        assertNull(n.getAgency());
        assertTrue(c.getNotifications().contains(n));

        a.addNotification(n);
        assertSame(a, n.getAgency());
        assertNull(n.getCustomer());
        assertTrue(a.getNotifications().contains(n));
        assertTrue(c.getNotifications().isEmpty());
    }

    @Test
    void detachingClearsBothSides() {
        Customer c = customer();
        Notification n = notification("N2");
        c.addNotification(n);
        c.detachNotification(n);
        assertNull(n.getCustomer());
        assertTrue(c.getNotifications().isEmpty());
    }

    @Test
    void tripAssociationIsBidirectional() {
        Trip t = trip();
        Notification n = notification("N3");
        t.addNotification(n);
        assertSame(t, n.getTrip());
        assertEquals(1, t.getNotifications().size());

        t.removeNotification(n);
        assertNull(n.getTrip());
        assertTrue(t.getNotifications().isEmpty());
    }
}
