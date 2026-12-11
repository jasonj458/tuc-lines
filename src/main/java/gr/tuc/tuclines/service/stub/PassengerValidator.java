package gr.tuc.tuclines.service.stub;

import java.util.HashSet;
import java.util.Locale;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;

final class PassengerValidator {
    private PassengerValidator() {}

    static void validate(PricingRequest input) throws BookingException {
        var drivers = new HashSet<Integer>();
        var plates = new HashSet<String>();
        for (PassengerRequest p : input.passengers()) {
            if (p.dateOfBirth().isAfter(input.departureDate())) {
                throw invalid("Γέννηση μετά την αναχώρηση.");
            }
        }
        for (VehicleRequest v : input.vehicles()) {
            int index = v.driverPassengerIndex();
            if (index >= input.passengers().size() || !drivers.add(index)
                    || !plates.add(v.licensePlate().strip().toUpperCase(Locale.ROOT))) {
                throw invalid("Λάθος οδηγός ή διπλή πινακίδα.");
            }
            PassengerRequest driver = input.passengers().get(index);
            if (driver.dateOfBirth().isAfter(input.departureDate().minusYears(18))
                    || driver.category() == PassengerCategory.CHILD
                    || driver.category() == PassengerCategory.INFANT) {
                throw invalid("Ο οδηγός πρέπει να είναι ενήλικος.");
            }
        }
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, BookingException.Reason.INVALID_REQUEST);
    }
}
