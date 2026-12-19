package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.users.Customer;

/** Κράτηση ιδιώτη: ανήκει σε έναν Customer. */
public class CustomerBookingBuilder extends BookingBuilder {

    private Customer customer;

    public CustomerBookingBuilder forCustomer(Customer customer) {
        this.customer = customer;
        return this;
    }

    @Override
    protected void requireOwnerParts() {
        if (customer == null) {
            throw new IllegalStateException("the booking needs a customer");
        }
    }

    @Override
    protected void attachToOwner(Booking booking) {
        customer.addBooking(booking);
    }
}
