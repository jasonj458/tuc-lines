package gr.tuc.tuclines.service.builder;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.users.Agency;

/** Κράτηση πρακτορείου: ανήκει σε ένα Agency, που πρέπει να είναι ενεργό. */
public class AgencyBookingBuilder extends BookingBuilder {

    private Agency agency;

    public AgencyBookingBuilder forAgency(Agency agency) {
        this.agency = agency;
        return this;
    }

    @Override
    protected void requireOwnerParts() {
        if (agency == null) {
            throw new IllegalStateException("the booking needs an agency");
        }
        if (!Boolean.TRUE.equals(agency.getIsActive())) {
            throw new IllegalStateException("agency " + agency.getAgencyCode() + " is not active");
        }
    }

    @Override
    protected void attachToOwner(Booking booking) {
        agency.addBooking(booking);
    }
}
