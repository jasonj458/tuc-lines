package gr.tuc.tuclines.model.users;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.model.booking.Booking;

class CustomerAssociationTest {

    private static Customer customer(String username) {
        return new Customer(username, null, null, null, null, null, null);
    }

    private static void runTogether(Runnable first, Runnable second) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread firstThread = concurrent(ready, start, first, failure);
        Thread secondThread = concurrent(ready, start, second, failure);
        firstThread.start();
        secondThread.start();
        ready.await();
        start.countDown();
        firstThread.join();
        secondThread.join();

        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    private static Thread concurrent(CountDownLatch ready, CountDownLatch start, Runnable action,
            AtomicReference<Throwable> failure) {
        Thread thread = new Thread(() -> {
            try {
                ready.countDown();
                start.await();
                action.run();
            } catch (Throwable throwable) {
                failure.compareAndSet(null, throwable);
            }
        });
        thread.setDaemon(true);
        return thread;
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
    void duplicateMethodTypeIsRejected() {
        Customer customer = customer("u1");
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);
        customer.addPaymentMethod(card);

        assertThrows(IllegalArgumentException.class, () -> customer.addPaymentMethod(
                new PaymentMethod(PaymentMethodType.CARD, "**** 1111", Boolean.FALSE)));

        assertEquals(List.of(card), customer.getPaymentMethods());

        customer.addPaymentMethod(new PaymentMethod(PaymentMethodType.IRIS, "iris", Boolean.FALSE));
        assertEquals(2, customer.getPaymentMethods().size());
    }

    @Test
    void moveToTransfersOwnershipAtomically() throws InterruptedException {
        Customer first = customer("u1");
        Customer second = customer("u2");
        Customer third = customer("u3");
        PaymentMethod card = new PaymentMethod(PaymentMethodType.CARD, "**** 4242", Boolean.TRUE);
        first.addPaymentMethod(card);

        runTogether(() -> card.moveTo(second), () -> card.moveTo(third));

        Customer registered = Stream.of(first, second, third)
                .filter(candidate -> candidate.getPaymentMethods().stream().anyMatch(method -> method == card))
                .findFirst().orElseThrow();
        assertTrue(registered == second || registered == third);
        assertSame(registered, card.getOwner());
        assertEquals(1, Stream.of(first, second, third)
                .filter(candidate -> candidate.getPaymentMethods().stream().anyMatch(method -> method == card))
                .count());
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
        Booking booking = gr.tuc.tuclines.model.booking.BookingFixtures.booking("B1");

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
        assertThrows(UnsupportedOperationException.class,
                () -> snapshot.add(gr.tuc.tuclines.model.booking.BookingFixtures.booking("B2")));

        customer.addBooking(gr.tuc.tuclines.model.booking.BookingFixtures.booking("B3"));
        assertEquals(0, snapshot.size());
        assertEquals(1, customer.getBookings().size());
    }
}
