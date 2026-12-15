package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.model.booking.Booking;

class CustomerAssociationTest {

    private static Customer customer(String username) {
        return new Customer(username, null, null, null, null, null, null);
    }

    @Test
    void paymentMethodsAreRegisteredOncePerOwner() {
        Customer customer = customer("u1");
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);

        customer.addPaymentMethod(card);
        customer.addPaymentMethod(card);

        assertEquals(List.of(card), customer.getPaymentMethods());
    }

    @Test
    void paymentMethodCannotBeSharedBetweenCustomers() {
        Customer first = customer("u1");
        Customer second = customer("u2");
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);
        first.addPaymentMethod(card);

        assertThrows(IllegalArgumentException.class, () -> second.addPaymentMethod(card));

        assertEquals(List.of(card), first.getPaymentMethods());
        assertEquals(List.of(), second.getPaymentMethods());
    }

    @Test
    void removedPaymentMethodCanBeAddedToAnotherCustomer() {
        Customer first = customer("u1");
        Customer second = customer("u2");
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);
        first.addPaymentMethod(card);
        first.addPaymentMethod(new PaymentMethod(PaymentMethodType.IRIS, "iris", Boolean.FALSE));

        first.removePaymentMethod(card);
        second.addPaymentMethod(card);

        assertEquals(1, first.getPaymentMethods().size());
        assertEquals(List.of(card), second.getPaymentMethods());
    }

    @Test
    void nullAndAbsentPaymentMethodsAreIgnoredOrRejected() {
        Customer customer = customer("u1");

        assertThrows(NullPointerException.class, () -> customer.addPaymentMethod(null));
        assertDoesNotThrow(() -> customer.removePaymentMethod(null));
        assertDoesNotThrow(() -> customer.removePaymentMethod(
                new PaymentMethod(PaymentMethodType.CARD, "x", Boolean.FALSE)));
    }

    @Test
    void paymentMethodViewsAreImmutableSnapshots() {
        Customer customer = customer("u1");
        List<PaymentMethod> snapshot = customer.getPaymentMethods();

        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(new PaymentMethod(PaymentMethodType.CARD, "x", Boolean.FALSE)));

        customer.addPaymentMethod(new PaymentMethod(PaymentMethodType.CARD, "x", Boolean.FALSE));
        assertEquals(0, snapshot.size());
        assertEquals(1, customer.getPaymentMethods().size());
    }

    @Test
    void bookingsAreRegisteredOnceAndCanBeRemoved() {
        Customer customer = customer("u1");
        Booking booking = new Booking();

        customer.addBooking(booking);
        customer.addBooking(booking);

        assertEquals(List.of(booking), customer.getBookings());

        customer.removeBooking(booking);
        assertEquals(List.of(), customer.getBookings());
    }

    @Test
    void nullBookingsAreRejectedAndViewsAreImmutable() {
        Customer customer = customer("u1");
        List<Booking> snapshot = customer.getBookings();

        assertThrows(NullPointerException.class, () -> customer.addBooking(null));
        assertDoesNotThrow(() -> customer.removeBooking(null));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(new Booking()));

        customer.addBooking(new Booking());
        assertEquals(0, snapshot.size());
        assertEquals(1, customer.getBookings().size());
    }
}
