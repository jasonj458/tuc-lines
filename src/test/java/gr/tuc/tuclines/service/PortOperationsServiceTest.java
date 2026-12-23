package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.network.*;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.simulation.SystemClock;

class PortOperationsServiceTest {
    @TempDir
    Path storage;

    private JsonDAOFactory daos;
    private TripInventoryService inventory;
    private BookingLifecycleService bookings;
    private PortOperationsService ops;
    private String currentUser;
    private Trip trip;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 6, 10, 0));
        daos = new JsonDAOFactory(storage);
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.valueOf(3));
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.valueOf(4));
        daos.getPortDAO().save("CHQ", chq);
        daos.getPortDAO().save("PIR", pir);

        Ship ship = new Ship("KYD", "Κύδων", Duration.ofMinutes(30));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 50));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 10));
        daos.getShipDAO().save("KYD", ship);

        Route route = new Route("T101", LocalTime.of(21, 0), Duration.ofHours(6), "DAILY",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, chq, pir, ship);
        route.putRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH, BigDecimal.valueOf(35), null));
        daos.getRouteDAO().save("T101", route);

        trip = route.scheduleTrip("T101-20270706",
                LocalDateTime.of(2027, 7, 6, 21, 0), LocalDateTime.of(2027, 7, 7, 3, 0), ship);
        daos.getTripDAO().save(trip.getTripCode(), trip);

        daos.getUserDAO().save("cust", new Customer("cust", "pass", "Πελάτης", null, "c@test.gr", "690", ChannelType.EMAIL));
        daos.getUserDAO().save("staff-chq", new PortStaff("staff-chq", "pass", "PS-CHQ", chq));
        daos.getUserDAO().save("staff-pir", new PortStaff("staff-pir", "pass", "PS-PIR", pir));

        inventory = new TripInventoryService(daos.getTripDAO());
        bookings = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO()),
                new StubPaymentService(SystemClock.getInstance().asClock()), new StandardRefundPolicy());
        ops = new PortOperationsService(daos, () -> currentUser, new SystemConfig(5, 3, 30));
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void checkInIsRefusedWhileTheSameBookingIsBeingCancelled() throws BookingException {
        // Ο πάροχος πληρωμών είναι αργός: την ώρα της επιστροφής ο υπάλληλος δοκιμάζει check-in.
        var stub = new StubPaymentService(SystemClock.getInstance().asClock());
        var checkInDuringRefund = new java.util.ArrayList<RuntimeException>();
        var slowPayments = new gr.tuc.tuclines.interfaces.PaymentService() {
            String bookingCode;
            String otherTicket;

            @Override
            public gr.tuc.tuclines.interfaces.PaymentReceipt charge(PaymentRequest request, java.util.UUID id)
                    throws BookingException {
                return stub.charge(request, id);
            }

            @Override
            public gr.tuc.tuclines.interfaces.RefundReceipt refund(gr.tuc.tuclines.interfaces.RefundRequest request,
                    java.util.UUID id) throws BookingException {
                try {
                    ops.checkIn(bookingCode, otherTicket, "ID200", "");
                } catch (RuntimeException refused) {
                    checkInDuringRefund.add(refused);
                }
                return stub.refund(request, id);
            }

            @Override
            public boolean hasNoPaymentEffect(java.util.UUID id) {
                return stub.hasNoPaymentEffect(id);
            }
        };
        bookings = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO()),
                slowPayments, new StandardRefundPolicy());
        var request = new BookingRequest("T101-20270706", "T101", trip.getDepartureDateTime().toLocalDate(), "cust",
                List.of(new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 1, 1),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null, "ID100"),
                        new PassengerRequest("Γιάννης Κ", LocalDate.of(1992, 1, 1),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null, "ID200")), List.of(), null);
        var pending = bookings.createBooking(request);
        var confirmed = bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        slowPayments.bookingCode = pending.bookingCode();
        slowPayments.otherTicket = confirmed.ticketNumbers().get(1);
        currentUser = "staff-chq";
        SystemClock.getInstance().setTime(trip.getDepartureDateTime().minusHours(1));

        bookings.cancelBooking(pending.bookingCode(), List.of(confirmed.ticketNumbers().get(0)));

        assertEquals(1, checkInDuringRefund.size());
        assertEquals("Η κράτηση αλλάζει αυτή τη στιγμή· δοκιμάστε ξανά.", checkInDuringRefund.get(0).getMessage());
        // Μετά το τέλος της ακύρωσης το check-in του επιβάτη που μένει περνά κανονικά.
        ops.checkIn(pending.bookingCode(), confirmed.ticketNumbers().get(1), "ID200", "");
        assertEquals(true, daos.getBookingDAO().findById(pending.bookingCode()).orElseThrow()
                .getTickets().get(1).isCheckedIn());
    }

    @Test
    void checkInBlocksCancelAndModifyWhileDepartMarksNoShowAndReloadSurvives() throws BookingException {
        var reqChecked = new BookingRequest("T101-20270706", "T101", trip.getDepartureDateTime().toLocalDate(), "cust",
                List.of(new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 1, 1),
                        PassengerCategory.ADULT, SeatCategory.DECK, null, null, "ID100")), List.of(), null);
        var p1 = bookings.createBooking(reqChecked);
        var c1 = bookings.confirmBooking(p1.bookingCode(),
                new PaymentRequest(p1.bookingCode(), p1.quote().totalAmount(), PaymentMethodType.CARD));

        var reqNoShow = new BookingRequest("T101-20270706", "T101", trip.getDepartureDateTime().toLocalDate(), "cust",
                List.of(new PassengerRequest("Γιάννης Κ", LocalDate.of(1992, 1, 1),
                        PassengerCategory.ADULT, SeatCategory.DECK, null, null, "ID200")), List.of(), null);
        var p2 = bookings.createBooking(reqNoShow);
        bookings.confirmBooking(p2.bookingCode(),
                new PaymentRequest(p2.bookingCode(), p2.quote().totalAmount(), PaymentMethodType.CARD));

        currentUser = "staff-chq";
        assertEquals("CHQ", ops.assignedPortCode());
        SystemClock.getInstance().setTime(trip.getDepartureDateTime().minusHours(1));
        ops.checkIn(p1.bookingCode(), c1.ticketNumbers().get(0), " id100 ", " ");

        assertEquals(Reason.NOT_CANCELLABLE, assertThrows(BookingException.class,
                () -> bookings.cancelBooking(p1.bookingCode(), List.of())).reason());
        assertEquals(Reason.NOT_MODIFIABLE, assertThrows(BookingException.class,
                () -> bookings.renamePassenger(p1.bookingCode(), c1.ticketNumbers().get(0), "Μαρία Παπά")).reason());
        assertEquals(Reason.NOT_MODIFIABLE, assertThrows(BookingException.class,
                () -> bookings.quoteCategoryChange(p1.bookingCode(), c1.ticketNumbers().get(0),
                        SeatCategory.NUMBERED_SEAT)).reason());

        SystemClock.getInstance().setTime(trip.getDepartureDateTime().plusMinutes(5));
        ops.depart(trip.getTripCode());

        assertEquals(TicketStatus.NO_SHOW, daos.getBookingDAO().findById(p2.bookingCode()).orElseThrow()
                .getTickets().get(0).getStatus());

        var reloadedDaos = new JsonDAOFactory(storage);
        var reloadedInventory = new TripInventoryService(reloadedDaos.getTripDAO());
        new BookingLifecycleService(reloadedDaos, reloadedInventory,
                new TariffPricingService(reloadedDaos.getTripDAO()),
                new StubPaymentService(SystemClock.getInstance().asClock()), new StandardRefundPolicy());

        currentUser = "staff-pir";
        ops.arrive(trip.getTripCode());
        assertEquals(BookingStatus.COMPLETED, daos.getBookingDAO().findById(p1.bookingCode()).orElseThrow().getStatus());
    }

    // ---------------- FR-49: προσωρινή έξοδος και επανείσοδος ----------------

    @Test
    void passengerLeavesAndComesBackWithoutASecondCheckIn() throws BookingException {
        String[] codes = bookedPassengerWithCar();
        ops.checkIn(codes[0], codes[1], "ID100", "");

        ops.temporaryExit(codes[0], codes[1]);
        assertThrows(IllegalStateException.class, () -> ops.temporaryExit(codes[0], codes[1]));
        assertThrows(IllegalStateException.class, () -> ops.checkIn(codes[0], codes[1], "ID100", ""));
        assertThrows(IllegalArgumentException.class, () -> ops.reenter(codes[0], codes[1], "ΑΛΛΟ"));
        // Η έξοδος αποθηκεύεται και επιβιώνει από επανεκκίνηση.
        var reloaded = (gr.tuc.tuclines.model.booking.PassengerTicket) new JsonDAOFactory(storage).getBookingDAO()
                .findById(codes[0]).orElseThrow().getTickets().get(0);
        assertEquals(true, reloaded.isTemporarilyOut());

        ops.reenter(codes[0], codes[1], "id100");
        assertThrows(IllegalStateException.class, () -> ops.reenter(codes[0], codes[1], "ID100"));

        SystemClock.getInstance().setTime(trip.getDepartureDateTime());
        ops.depart(trip.getTripCode());
        assertEquals(TicketStatus.ACTIVE, ticketStatus(codes[0], 0));
    }

    @Test
    void driverWhoNeverComesBackIsNoShowTogetherWithTheCar() throws BookingException {
        String[] codes = bookedPassengerWithCar();
        assertThrows(IllegalStateException.class, () -> ops.temporaryExit(codes[0], codes[1]));  // χωρίς check-in
        ops.checkIn(codes[0], codes[1], "ID100", "");
        ops.checkIn(codes[0], codes[2], "XNA1234", "");
        assertThrows(IllegalStateException.class, () -> ops.temporaryExit(codes[0], codes[2]));  // όχημα
        ops.temporaryExit(codes[0], codes[1]);

        SystemClock.getInstance().setTime(trip.getDepartureDateTime());
        assertThrows(IllegalStateException.class, () -> ops.reenter(codes[0], codes[1], "ID100"));   // έκλεισε
        ops.depart(trip.getTripCode());

        assertEquals(TicketStatus.NO_SHOW, ticketStatus(codes[0], 0));
        assertEquals(TicketStatus.NO_SHOW, ticketStatus(codes[0], 1));
    }

    @Test
    void checkInShowsTheSpecialNeedsOfThePassenger() throws BookingException {
        String[] codes = bookedPassengerWithCar();
        assertEquals("Αναπηρικό αμαξίδιο", ops.checkIn(codes[0], codes[1], "ID100", ""));
        assertEquals("", ops.checkIn(codes[0], codes[2], "XNA1234", ""));
    }

    private TicketStatus ticketStatus(String booking, int index) {
        return daos.getBookingDAO().findById(booking).orElseThrow().getTickets().get(index).getStatus();
    }

    /** Επιβεβαιωμένη κράτηση με ανοικτό check-in: {κράτηση, εισιτήριο επιβάτη-οδηγού, εισιτήριο οχήματος}. */
    private String[] bookedPassengerWithCar() throws BookingException {
        trip.getRoute().putRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, "CAR", Season.HIGH,
                BigDecimal.valueOf(60), null));
        var pending = bookings.createBooking(new BookingRequest("T101-20270706", "T101",
                trip.getDepartureDateTime().toLocalDate(), "cust",
                List.of(new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 1, 1), PassengerCategory.ADULT,
                        SeatCategory.DECK, null, "Αναπηρικό αμαξίδιο", "ID100")),
                List.of(new gr.tuc.tuclines.interfaces.VehicleRequest(VehicleCategory.CAR, "XNA1234", 0)), null));
        var confirmed = bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        currentUser = "staff-chq";
        SystemClock.getInstance().setTime(trip.getDepartureDateTime().minusHours(1));
        return new String[] {pending.bookingCode(), confirmed.ticketNumbers().get(0), confirmed.ticketNumbers().get(1)};
    }

    @Test
    void vehicleCheckInRejectedWhileDriverTemporarilyOutAndCheckInBlockedWhilePaymentUnresolved() throws Exception {
        String[] ids = bookedPassengerWithCar();
        ops.checkIn(ids[0], ids[1], "ID100", null);
        ops.temporaryExit(ids[0], ids[1]);
        assertThrows(IllegalArgumentException.class, () -> ops.checkIn(ids[0], ids[2], "XNA1234", null));

        ops.reenter(ids[0], ids[1], "ID100");
        var booking = daos.getBookingDAO().findById(ids[0]).orElseThrow();
        booking.setPaymentUnresolved(true);
        daos.getBookingDAO().save(ids[0], booking);
        assertThrows(IllegalStateException.class, () -> ops.checkIn(ids[0], ids[2], "XNA1234", null));

        // Checked-in passenger can still temporaryExit & reenter while another ticket has paymentUnresolved.
        ops.temporaryExit(ids[0], ids[1]);
        ops.reenter(ids[0], ids[1], "ID100");
        org.junit.jupiter.api.Assertions.assertTrue(
                daos.getBookingDAO().findById(ids[0]).orElseThrow().getTickets().get(0).isPresent());
    }
}
