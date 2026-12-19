package gr.tuc.tuclines.service.builder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.NetworkFixtures;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.simulation.SystemClock;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookingBuilderTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 1, 10, 0);

    private final Trip trip = NetworkFixtures.trip(NetworkFixtures.bareRoute("R1"), "T1");
    private final PassengerData maria = new PassengerData("Maria Papadaki", "AB1", PassengerCategory.ADULT, SeatCategory.DECK);
    private final PassengerData nikos = new PassengerData("Nikos Papadakis", "AB2", PassengerCategory.CHILD, SeatCategory.DECK);

    @BeforeEach
    void fixedTime() {
        SystemClock.getInstance().setTime(NOW);
    }

    @AfterEach
    void realTime() {
        SystemClock.getInstance().useRealTime();
    }

    private static Customer customer() {
        return new Customer("maria", null, null, null, null, null, null);
    }

    private static Agency agency(boolean active) {
        return new Agency("AEGH", null, null, null, null, active, new AgencyWallet(null, null));
    }

    @Test
    void customerBookingHasTicketsOwnerAndHoldTime() {
        Customer customer = customer();
        Booking booking = new CustomerBookingBuilder()
                .forCustomer(customer)
                .withBookingCode("B1")
                .forTrip(trip)
                .addPassenger(maria)
                .addPassenger(nikos)
                .build();

        assertEquals(BookingStatus.PENDING, booking.getStatus());
        assertEquals(2, booking.getTickets().size());
        assertEquals("B1-1", booking.getTickets().get(0).getTicketNumber());
        assertSame(customer, booking.getCustomer());
        assertTrue(customer.getBookings().contains(booking));
        assertEquals(NOW, booking.getCreatedAt());
        assertEquals(NOW.plusMinutes(5), booking.getExpiresAt());     // reservationHoldMinutes
    }

    @Test
    void vehicleIsLinkedToItsDriverPassenger() {
        Booking booking = new CustomerBookingBuilder()
                .forCustomer(customer())
                .withBookingCode("B1")
                .forTrip(trip)
                .addPassenger(maria)
                .addVehicle(new VehicleData("XNA-1234", VehicleCategory.CAR, "AB1"))
                .build();

        PassengerTicket driver = (PassengerTicket) booking.getTickets().get(0);
        VehicleTicket car = (VehicleTicket) booking.getTickets().get(1);
        assertSame(driver, car.getDriver());
    }

    @Test
    void holdTimeCanBeChanged() {
        Booking booking = new CustomerBookingBuilder().forCustomer(customer()).withBookingCode("B1")
                .forTrip(trip).addPassenger(maria).withHoldMinutes(15).build();
        assertEquals(NOW.plusMinutes(15), booking.getExpiresAt());
    }

    @Test
    void agencyBookingBelongsToTheAgency() {
        Agency agency = agency(true);
        Booking booking = new AgencyBookingBuilder()
                .forAgency(agency)
                .withBookingCode("B2")
                .forTrip(trip)
                .addPassenger(maria)
                .build();
        assertSame(agency, booking.getAgency());
        assertTrue(agency.getBookings().contains(booking));
    }

    @Test
    void inactiveAgencyCannotBook() {
        AgencyBookingBuilder builder = new AgencyBookingBuilder();
        builder.forAgency(agency(false)).withBookingCode("B2").forTrip(trip).addPassenger(maria);
        assertThrows(IllegalStateException.class, builder::build);
    }

    @Test
    void incompleteBookingsAreRejected() {
        assertThrows(IllegalStateException.class, () -> new CustomerBookingBuilder().build());       // τίποτα
        assertThrows(IllegalStateException.class, () -> new CustomerBookingBuilder()                 // χωρίς κωδικό
                .forCustomer(customer()).forTrip(trip).addPassenger(maria).build());
        assertThrows(IllegalStateException.class, () -> new CustomerBookingBuilder()                 // χωρίς δρομολόγιο
                .forCustomer(customer()).withBookingCode("B1").addPassenger(maria).build());
        assertThrows(IllegalStateException.class, () -> new CustomerBookingBuilder()                 // χωρίς επιβάτη
                .forCustomer(customer()).withBookingCode("B1").forTrip(trip).build());
        assertThrows(IllegalStateException.class, () -> new CustomerBookingBuilder()                 // χωρίς κάτοχο
                .withBookingCode("B1").forTrip(trip).addPassenger(maria).build());
    }

    @Test
    void holdTimeFollowsTheSystemConfig() {
        Booking booking = new CustomerBookingBuilder().forCustomer(customer()).withBookingCode("B1")
                .forTrip(trip).addPassenger(maria).withSystemConfig(new SystemConfig(10, 24, 30)).build();
        assertEquals(NOW.plusMinutes(10), booking.getExpiresAt());
    }

    @Test
    void passengerDetailsReachTheTicket() {
        PassengerData student = new PassengerData("Maria Papadaki", "AB1", PassengerCategory.STUDENT,
                SeatCategory.DECK, "STU-77", "wheelchair");
        Booking booking = new CustomerBookingBuilder().forCustomer(customer()).withBookingCode("B1")
                .forTrip(trip).addPassenger(student).build();
        PassengerTicket ticket = (PassengerTicket) booking.getTickets().get(0);
        assertEquals("STU-77", ticket.getDiscountDocumentNumber());
        assertEquals("wheelchair", ticket.getSpecialNeeds());
    }

    @Test
    void aBuilderBuildsOnlyOneBooking() {
        Customer customer = customer();
        BookingBuilder builder = new CustomerBookingBuilder().forCustomer(customer).withBookingCode("B1")
                .forTrip(trip).addPassenger(maria);
        builder.build();
        assertThrows(IllegalStateException.class, builder::build);
        assertEquals(1, customer.getBookings().size());
    }

    @Test
    void invalidPassengersAndVehiclesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new PassengerData(" ", "AB1", PassengerCategory.ADULT, SeatCategory.DECK));
        assertThrows(IllegalArgumentException.class, () -> new VehicleData("", VehicleCategory.CAR, "AB1"));

        PassengerData twin = new PassengerData("Other Person", "AB1", PassengerCategory.ADULT, SeatCategory.DECK);
        assertThrows(IllegalStateException.class, () -> base().addPassenger(twin).build());            // ίδιο έγγραφο

        assertThrows(IllegalStateException.class, () -> base().addPassenger(nikos)                      // παιδί οδηγός
                .addVehicle(new VehicleData("XNA-1", VehicleCategory.CAR, "AB2")).build());
        assertThrows(IllegalStateException.class, () -> base()                                          // ίδιος οδηγός δύο οχήματα
                .addVehicle(new VehicleData("XNA-1", VehicleCategory.CAR, "AB1"))
                .addVehicle(new VehicleData("XNA-2", VehicleCategory.MOTORCYCLE, "AB1")).build());
        PassengerData other = new PassengerData("Giorgos", "AB3", PassengerCategory.ADULT, SeatCategory.DECK);
        assertThrows(IllegalStateException.class, () -> base().addPassenger(other)                      // ίδια πινακίδα
                .addVehicle(new VehicleData("XNA-1", VehicleCategory.CAR, "AB1"))
                .addVehicle(new VehicleData("XNA-1", VehicleCategory.CAR, "AB3")).build());
    }

    /** Έγκυρη βάση (πελάτης, κωδικός, δρομολόγιο, η Maria). */
    private BookingBuilder base() {
        return new CustomerBookingBuilder().forCustomer(customer()).withBookingCode("B1").forTrip(trip).addPassenger(maria);
    }

    @Test
    void vehicleWithoutADriverPassengerIsRejected() {
        BookingBuilder builder = new CustomerBookingBuilder().forCustomer(customer()).withBookingCode("B1")
                .forTrip(trip).addPassenger(maria).addVehicle(new VehicleData("XNA-1", VehicleCategory.CAR, "ZZ9"));
        assertThrows(IllegalStateException.class, builder::build);
    }
}
