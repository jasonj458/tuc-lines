package gr.tuc.tuclines;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.InventoryService;
import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.TripSearchService;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.BookingStatus;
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
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethod;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.AccountServiceImpl;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.BookingQueryServiceImpl;
import gr.tuc.tuclines.service.NotificationQueryServiceImpl;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.service.TripInventoryService;
import gr.tuc.tuclines.service.TripSearchServiceImpl;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.simulation.SystemClock;

/** Δεδομένα επίδειξης και κοινές υπηρεσίες για τις οθόνες της εφαρμογής. */
public final class DemoBookingsFixture {

    public static final String CUSTOMER_ID = "demo-customer";

    private static final Map<String, String> PORT_CODES_BY_NAME = Map.of(
            "Χανιά", "CHQ",
            "Πειραιάς", "PIR",
            "Ηράκλειο", "HER",
            "Σαντορίνη", "JTR",
            "Μήλος", "MLO"
    );

    private final InMemoryDAOFactory daos;
    public final TripSearchService tripSearchService;
    public final InventoryService inventoryService;
    public final BookingService bookingService;
    public final BookingQueryService queryService;
    public final AccountService accountService;
    public final NotificationQueryService notificationQueryService;
    public final Function<String, String> routeCodeLookup;
    public final List<String> portNames;
    public final LocalDate defaultSearchDate;
    public final Set<LocalDate> scheduledDates;
    private final AtomicReference<String> sessionUser;

    private DemoBookingsFixture(
            InMemoryDAOFactory daos,
            TripSearchService tripSearchService,
            InventoryService inventoryService,
            BookingService bookingService,
            BookingQueryService queryService,
            AccountService accountService,
            NotificationQueryService notificationQueryService,
            Function<String, String> routeCodeLookup,
            List<String> portNames,
            LocalDate defaultSearchDate,
            Set<LocalDate> scheduledDates,
            AtomicReference<String> sessionUser) {
        this.daos = daos;
        this.tripSearchService = tripSearchService;
        this.inventoryService = inventoryService;
        this.bookingService = bookingService;
        this.queryService = queryService;
        this.accountService = accountService;
        this.notificationQueryService = notificationQueryService;
        this.routeCodeLookup = routeCodeLookup;
        this.portNames = portNames;
        this.defaultSearchDate = defaultSearchDate;
        this.scheduledDates = scheduledDates;
        this.sessionUser = sessionUser;
    }

    public String getCurrentUser() {
        return sessionUser.get();
    }

    public void setCurrentUser(String username) {
        sessionUser.set(username);
    }

    public static DemoBookingsFixture create() {
        var daos = new InMemoryDAOFactory();
        var chania = new Port("CHQ", "Σούδα", "Χανιά", new BigDecimal("2.00"));
        var piraeus = new Port("PIR", "Πειραιάς", "Πειραιάς", new BigDecimal("2.50"));
        var heraklion = new Port("HER", "Ηράκλειο", "Ηράκλειο", new BigDecimal("2.00"));
        var santorini = new Port("JTR", "Αθηνιός", "Σαντορίνη", new BigDecimal("2.00"));
        var milos = new Port("MLO", "Αδάμαντας", "Μήλος", new BigDecimal("1.80"));
        List<Port> ports = List.of(chania, piraeus, heraklion, santorini, milos);

        var ship1 = createShip("S1", "Κύδων Παλάς", 120, 60, 20, 12, 40, 20, 10);
        var ship2 = createShip("S2", "Φαιστός Παλάς", 100, 50, 16, 10, 35, 18, 8);

        LocalDate baseDate = SystemClock.getInstance().now().toLocalDate().plusDays(1);
        LocalDate dep1Date = baseDate.plusDays(9);
        LocalDate dep2Date = dep1Date.plusDays(3);

        Map<String, Route> routesByCode = new HashMap<>();
        for (int i = 0; i < ports.size(); i++) {
            for (int j = 0; j < ports.size(); j++) {
                if (i == j) {
                    continue;
                }
                Port from = ports.get(i);
                Port to = ports.get(j);
                String code = from.getPortCode() + "-" + to.getPortCode();
                LocalTime depTime = (i + j) % 2 == 0 ? LocalTime.of(9, 0) : LocalTime.of(21, 0);
                Duration duration = estimateDuration(from.getPortCode(), to.getPortCode());
                Ship defaultShip = (i + j) % 2 == 0 ? ship1 : ship2;
                if ("CHQ-PIR".equals(code)) {
                    depTime = LocalTime.of(21, 0);
                    defaultShip = ship1;
                } else if ("HER-JTR".equals(code)) {
                    depTime = LocalTime.of(9, 0);
                    defaultShip = ship1;
                }
                Route route = createRoute(code, depTime, duration, from, to, defaultShip, baseDate);
                daos.getRouteDAO().save(code, route);
                routesByCode.put(code, route);
            }
        }

        Map<String, String> tripToRoute = new HashMap<>();
        Set<LocalDate> dates = new LinkedHashSet<>();

        for (int day = 0; day < 14; day++) {
            LocalDate date = baseDate.plusDays(day);
            dates.add(date);

            for (Route route : routesByCode.values()) {
                String routeCode = route.getRouteCode();
                LocalDateTime departure = date.atTime(route.getDepartureTime());
                LocalDateTime arrival = departure.plus(route.getDuration());
                String tripCode;
                if ("CHQ-PIR".equals(routeCode) && date.equals(dep1Date)) {
                    tripCode = "TL101";
                } else if ("HER-JTR".equals(routeCode) && date.equals(dep2Date)) {
                    tripCode = "TL204";
                } else {
                    tripCode = "TL-" + routeCode.replace("-", "") + "-D" + String.format("%02d", day + 1);
                }
                Trip trip = route.scheduleTrip(tripCode, departure, arrival, route.getDefaultShip());
                daos.getTripDAO().save(trip.getTripCode(), trip);
                tripToRoute.put(trip.getTripCode(), routeCode);

                if ("CHQ-PIR".equals(routeCode)) {
                    LocalDateTime morningDep = date.atTime(9, 30);
                    String morningCode = "TL102-D" + String.format("%02d", day + 1);
                    Trip morningTrip = route.scheduleTrip(morningCode, morningDep, morningDep.plusHours(7), ship2);
                    daos.getTripDAO().save(morningTrip.getTripCode(), morningTrip);
                    tripToRoute.put(morningTrip.getTripCode(), routeCode);
                }
            }
        }

        var demoCustomer = new Customer(
                CUSTOMER_ID, "demo123", "Μαρία Παππά", "maria@tuclines.example", "6900000000",
                "ΑΦΜ 123456789", ChannelType.EMAIL);
        demoCustomer.addPaymentMethod(new PaymentMethod(PaymentMethodType.CARD, "•••• 1234", true));
        daos.getUserDAO().save(CUSTOMER_ID, demoCustomer);
        daos.getUserDAO().save("port-staff", new PortStaff("port-staff", "staff123", "PS-CHQ-01", chania));
        daos.getUserDAO().save("admin", new Admin("admin", "admin123", "ADM-01"));

        var inventory = new TripInventoryService(daos.getTripDAO());
        var pricing = new TariffPricingService(daos.getTripDAO());
        var payments = new StubPaymentService(SystemClock.getInstance().asClock());
        var lifecycle = new BookingLifecycleService(daos, inventory, pricing, payments, new StandardRefundPolicy());
        var rawSearch = new TripSearchServiceImpl(daos.getRouteDAO(), daos.getTripDAO());
        TripSearchService searchService = (originPort, destinationPort, departureDate) ->
                rawSearch.findTripCodes(resolvePortCode(originPort), resolvePortCode(destinationPort), departureDate);

        seedConfirmedBooking(lifecycle, "TL101", "CHQ-PIR", dep1Date,
                List.of(
                        new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 5, 12),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null),
                        new PassengerRequest("Ελένη Παππά", LocalDate.of(1994, 8, 20),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null)),
                List.of(new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1234", 0)));

        seedConfirmedBooking(lifecycle, "TL204", "HER-JTR", dep2Date,
                List.of(new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 5, 12),
                        PassengerCategory.ADULT, SeatCategory.NUMBERED_SEAT, null, null)),
                List.of());

        seedNotification(daos, demoCustomer, "NTF-1", ChannelType.EMAIL,
                "Η κράτηση για το δρομολόγιο TL101 επιβεβαιώθηκε.",
                SystemClock.getInstance().now().minusHours(6), "TL101");
        seedNotification(daos, demoCustomer, "NTF-2", ChannelType.IN_APP,
                "Υπενθύμιση check-in 3 ώρες πριν την αναχώρηση του δρομολογίου TL204.",
                SystemClock.getInstance().now().minusHours(1), "TL204");

        List<String> names = ports.stream().map(Port::getLocation).toList();
        var sessionUser = new AtomicReference<>(CUSTOMER_ID);
        return new DemoBookingsFixture(
                daos,
                searchService,
                inventory,
                lifecycle,
                new BookingQueryServiceImpl(sessionUser::get, daos.getUserDAO(), daos.getBookingDAO()),
                new AccountServiceImpl(daos.getUserDAO(), sessionUser::get),
                new NotificationQueryServiceImpl(sessionUser::get, daos.getUserDAO()),
                tripCode -> tripToRoute.getOrDefault(tripCode, ""),
                names,
                baseDate,
                Set.copyOf(dates),
                sessionUser);
    }

    public void abandonPendingBooking(String bookingCode, String holdId) throws BookingException {
        if (holdId != null) {
            try {
                inventoryService.release(holdId);
            } catch (BookingException failure) {
                if (failure.reason() != Reason.HOLD_EXPIRED && failure.reason() != Reason.HOLD_NOT_FOUND) {
                    throw failure;
                }
            }
        }
        if (bookingCode != null) {
            daos.getBookingDAO().findById(bookingCode).ifPresent(booking -> {
                if (booking.getStatus() == BookingStatus.PENDING) {
                    if (booking.getCustomer() != null) {
                        booking.getCustomer().removeBooking(booking);
                    }
                    daos.getBookingDAO().delete(bookingCode);
                }
            });
        }
    }

    private static String resolvePortCode(String portNameOrCode) {
        if (portNameOrCode == null) {
            return "";
        }
        String trimmed = portNameOrCode.strip();
        return PORT_CODES_BY_NAME.getOrDefault(trimmed, trimmed);
    }

    private static Duration estimateDuration(String fromCode, String toCode) {
        if (("CHQ".equals(fromCode) && "PIR".equals(toCode))
                || ("PIR".equals(fromCode) && "CHQ".equals(toCode))
                || ("HER".equals(fromCode) && "PIR".equals(toCode))
                || ("PIR".equals(fromCode) && "HER".equals(toCode))) {
            return Duration.ofHours(9);
        }
        if (("CHQ".equals(fromCode) && "HER".equals(toCode))
                || ("HER".equals(fromCode) && "CHQ".equals(toCode))) {
            return Duration.ofHours(3);
        }
        return Duration.ofHours(4);
    }

    private static Ship createShip(String code, String name, int deck, int numbered, int cabin2, int cabin4,
            int cars, int motos, int trucks) {
        var ship = new Ship(code, name, Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, deck));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, numbered));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_2_BED, cabin2));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_4_BED, cabin4));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, cars));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.MOTORCYCLE, motos));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.TRUCK, trucks));
        return ship;
    }

    private static Route createRoute(String code, LocalTime depTime, Duration duration,
            Port from, Port to, Ship ship, LocalDate referenceDate) {
        var route = new Route(code, depTime, duration, "MON,TUE,WED,THU,FRI,SAT,SUN",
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

    private static void seedNotification(InMemoryDAOFactory daos, Customer customer, String id,
            ChannelType channel, String message, LocalDateTime sentAt, String tripCode) {
        var notification = new Notification(id, channel, message, NotificationStatus.SENT);
        notification.setSentAt(sentAt);
        notification.setCustomer(customer);
        daos.getTripDAO().findById(tripCode).ifPresent(notification::setTrip);
        daos.getNotificationDAO().save(id, notification);
    }

    private static void seedConfirmedBooking(BookingService lifecycle, String tripCode, String routeCode,
            LocalDate departureDate, List<PassengerRequest> passengers, List<VehicleRequest> vehicles) {
        try {
            PendingBooking pending = lifecycle.createBooking(new BookingRequest(
                    tripCode, routeCode, departureDate, CUSTOMER_ID, passengers, vehicles, null));
            lifecycle.confirmBooking(pending.bookingCode(), new PaymentRequest(
                    pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        } catch (BookingException failure) {
            throw new IllegalStateException("Αποτυχία αρχικοποίησης δεδομένων επίδειξης.", failure);
        }
    }
}
