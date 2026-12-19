package gr.tuc.tuclines;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.BookingQueryServiceImpl;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.service.TripInventoryService;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.simulation.SystemClock;

/** Αρχικά δεδομένα επίδειξης για προβολή, τροποποίηση και ακύρωση κρατήσεων (#37). */
final class DemoBookingsFixture {

    private static final String CUSTOMER_ID = "demo-customer";

    final BookingQueryService queryService;
    final BookingService bookingService;

    private DemoBookingsFixture(BookingQueryService queryService, BookingService bookingService) {
        this.queryService = queryService;
        this.bookingService = bookingService;
    }

    static DemoBookingsFixture create() {
        var daos = new InMemoryDAOFactory();
        var chania = new Port("CHQ", "Σούδα", "Χανιά", new BigDecimal("2.00"));
        var piraeus = new Port("PIR", "Πειραιάς", "Πειραιάς", new BigDecimal("2.50"));
        var heraklion = new Port("HER", "Ηράκλειο", "Ηράκλειο", new BigDecimal("2.00"));
        var santorini = new Port("JTR", "Αθηνιός", "Σαντορίνη", new BigDecimal("2.00"));

        var ship = new Ship("S1", "Κύδων Παλάς", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 120));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, 60));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_2_BED, 20));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_4_BED, 12));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.MOTORCYCLE, 20));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.TRUCK, 10));

        LocalDateTime dep1 = SystemClock.getInstance().now().plusDays(10)
                .withHour(21).withMinute(0).withSecond(0).withNano(0);
        LocalDateTime dep2 = dep1.plusDays(3).withHour(9).withMinute(0);

        var r1 = createRoute("CHQ-PIR", chania, piraeus, ship, dep1.toLocalDate());
        var r2 = createRoute("HER-JTR", heraklion, santorini, ship, dep2.toLocalDate());
        daos.getRouteDAO().save(r1.getRouteCode(), r1);
        daos.getRouteDAO().save(r2.getRouteCode(), r2);

        Trip t1 = r1.scheduleTrip("TL101", dep1, dep1.plusHours(9), ship);
        Trip t2 = r2.scheduleTrip("TL204", dep2, dep2.plusHours(4), ship);
        daos.getTripDAO().save(t1.getTripCode(), t1);
        daos.getTripDAO().save(t2.getTripCode(), t2);

        daos.getUserDAO().save(CUSTOMER_ID, new Customer(
                CUSTOMER_ID, "demo", "Μαρία Παππά", "maria@tuclines.example", "6900000000",
                "Κάρτα •••• 1234", ChannelType.EMAIL));

        var inventory = new TripInventoryService(daos.getTripDAO());
        var pricing = new TariffPricingService(daos.getTripDAO());
        var payments = new StubPaymentService(SystemClock.getInstance().asClock());
        var lifecycle = new BookingLifecycleService(daos, inventory, pricing, payments, new StandardRefundPolicy());
        var queries = new BookingQueryServiceImpl(() -> CUSTOMER_ID, daos.getUserDAO(), daos.getBookingDAO());

        seedConfirmedBooking(lifecycle, "TL101", "CHQ-PIR", dep1.toLocalDate(),
                List.of(
                        new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 5, 12),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null),
                        new PassengerRequest("Ελένη Παππά", LocalDate.of(1994, 8, 20),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null)),
                List.of(new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1234", 0)));

        seedConfirmedBooking(lifecycle, "TL204", "HER-JTR", dep2.toLocalDate(),
                List.of(new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 5, 12),
                        PassengerCategory.ADULT, SeatCategory.NUMBERED_SEAT, null, null)),
                List.of());

        return new DemoBookingsFixture(queries, lifecycle);
    }

    private static Route createRoute(String code, Port from, Port to, Ship ship, LocalDate referenceDate) {
        var route = new Route(code, LocalTime.of(21, 0), Duration.ofHours(9), "MON,WED,FRI,SUN",
                referenceDate.minusMonths(1), referenceDate.plusMonths(6), Boolean.TRUE, from, to, ship);
        for (Season season : Season.values()) {
            BigDecimal boost = season == Season.HIGH ? new BigDecimal("5.00") : BigDecimal.ZERO;
            route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, SeatCategory.DECK.name(),
                    season, new BigDecimal("35.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, SeatCategory.NUMBERED_SEAT.name(),
                    season, new BigDecimal("42.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, SeatCategory.CABIN_2_BED.name(),
                    season, new BigDecimal("95.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, SeatCategory.CABIN_4_BED.name(),
                    season, new BigDecimal("70.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, VehicleCategory.CAR.name(),
                    season, new BigDecimal("60.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, VehicleCategory.MOTORCYCLE.name(),
                    season, new BigDecimal("25.00").add(boost), null));
            route.addRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, VehicleCategory.TRUCK.name(),
                    season, new BigDecimal("140.00").add(boost), null));
        }
        return route;
    }

    private static void seedConfirmedBooking(BookingService lifecycle, String tripCode, String routeCode,
            LocalDate departureDate, List<PassengerRequest> passengers, List<VehicleRequest> vehicles) {
        try {
            PendingBooking pending = lifecycle.createBooking(new BookingRequest(
                    tripCode, routeCode, departureDate, CUSTOMER_ID, passengers, vehicles, null));
            lifecycle.confirmBooking(pending.bookingCode(), new PaymentRequest(
                    pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        } catch (BookingException ignored) {
            // Τα demo δεδομένα ξεκινούν σε έγκυρη κατάσταση.
        }
    }
}
