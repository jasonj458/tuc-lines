package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.operations.ChannelType;

class UserHierarchyTest {

    private static Customer customer(String username) {
        return new Customer(username, "pw", "Ada", "ada@example.com", "123", "billing", ChannelType.EMAIL);
    }

    @Test
    void userFieldsMatchDiagram() {
        Customer customer = customer("u1");
        Port port = NetworkFixtures.port("PIR");

        assertEquals("u1", customer.getUsername());
        assertEquals("pw", customer.getPassword());
        assertEquals("Ada", customer.getFullName());
        assertEquals("ada@example.com", customer.getEmail());
        assertEquals("123", customer.getPhone());
        assertEquals("billing", customer.getBillingDetails());
        assertEquals(ChannelType.EMAIL, customer.getNotificationChannel());

        customer.setPassword("new");
        customer.setFullName("Ada L.");
        customer.setEmail("ada2@example.com");
        customer.setPhone("456");
        customer.setBillingDetails("billing2");
        customer.setNotificationChannel(ChannelType.SMS);

        assertEquals("new", customer.getPassword());
        assertEquals("Ada L.", customer.getFullName());
        assertEquals("ada2@example.com", customer.getEmail());
        assertEquals("456", customer.getPhone());
        assertEquals("billing2", customer.getBillingDetails());
        assertEquals(ChannelType.SMS, customer.getNotificationChannel());

        PortStaff staff = new PortStaff("s1", "pw", "ST-1", port);
        Admin admin = new Admin("a1", "pw", "AD-1");

        assertEquals("ST-1", staff.getStaffId());
        assertSame(port, staff.getPort());
        assertEquals("AD-1", admin.getAdminId());
    }

    @Test
    void optionalFieldsCanBeNull() {
        Customer customer = new Customer("u1", null, null, null, null, null, null);

        assertNull(customer.getPassword());
        assertNull(customer.getFullName());
        assertNull(customer.getEmail());
        assertNull(customer.getPhone());
        assertNull(customer.getBillingDetails());
        assertNull(customer.getNotificationChannel());
    }

    @Test
    void requiredIdentifiersAndPortAreRejectedWhenNull() {
        assertThrows(NullPointerException.class,
                () -> new Customer(null, "pw", null, null, null, null, null));
        assertThrows(NullPointerException.class,
                () -> new PortStaff("s1", "pw", null, NetworkFixtures.port("PIR")));
        assertThrows(NullPointerException.class,
                () -> new PortStaff("s1", "pw", "ST-1", null));
        assertThrows(NullPointerException.class, () -> new Admin("a1", "pw", null));
    }

    @Test
    void equalityUsesUsernameWithinEachConcreteType() {
        assertEquals(customer("u1"), customer("u1"));
        assertEquals(customer("u1").hashCode(), customer("u1").hashCode());
        assertNotEquals(customer("u1"), customer("u2"));

        Port port = NetworkFixtures.port("PIR");
        assertNotEquals(new PortStaff("u1", "pw", "ST-1", port), customer("u1"));
        assertNotEquals(new PortStaff("u1", "pw", "ST-1", port),
                new Admin("u1", "pw", "AD-1"));
        assertEquals(new Admin("a1", "pw", "AD-1"), new Admin("a1", "other", "AD-2"));
    }
}
