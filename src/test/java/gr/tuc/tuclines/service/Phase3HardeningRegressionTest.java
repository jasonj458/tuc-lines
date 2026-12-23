package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.JCheckBox;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.controller.BookingController;
import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AgencyGateway;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.users.PaymentMethod;
import gr.tuc.tuclines.interfaces.AgencyRequestResult;
import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.BookingSummary;
import gr.tuc.tuclines.interfaces.Hold;
import gr.tuc.tuclines.interfaces.InventoryRequest;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentReceipt;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PaymentService;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.interfaces.RefundReceipt;
import gr.tuc.tuclines.interfaces.RefundRequest;
import gr.tuc.tuclines.interfaces.ResultsReport;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.ScenarioService;
import gr.tuc.tuclines.interfaces.SeatRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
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
import gr.tuc.tuclines.model.network.TripStatus;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.model.operations.WeatherBulletinKind;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyRequest;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Accommodation;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Passenger;
import gr.tuc.tuclines.model.users.AgencyRequestStatus;
import gr.tuc.tuclines.model.users.AgencyRequestType;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.TripSearchPanel;

class Phase3HardeningRegressionTest {

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void br010SalesCutoffEnforces30MinPassengersAnd60MinVehicles() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(45));
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO(), new SystemConfig(5, 3, 30));

        assertTrue(inventory.availability("T1").salesOpen());
        Hold passHold = inventory.hold("T1", new InventoryRequest(
                List.of(new SeatRequest(SeatCategory.DECK, 1)), List.of()),
                Duration.ofMinutes(5), ServiceFixtures.DEPARTURE);
        assertNotNull(passHold);

        BookingException vehicleRejected = assertThrows(BookingException.class, () -> inventory.hold("T1",
                new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, 1)),
                        List.of(new VehicleRequest(VehicleCategory.CAR, "ABC-1", 0))),
                Duration.ofMinutes(5), ServiceFixtures.DEPARTURE));
        assertEquals(BookingException.Reason.SALES_CLOSED, vehicleRejected.reason());

        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(20));
        assertFalse(inventory.availability("T1").salesOpen());
        BookingException passRejected = assertThrows(BookingException.class, () -> inventory.hold("T1",
                new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, 1)), List.of()),
                Duration.ofMinutes(5), ServiceFixtures.DEPARTURE));
        assertEquals(BookingException.Reason.SALES_CLOSED, passRejected.reason());
    }

    @Test
    void br010KeepsBothSalesCutoffsInclusive() throws BookingException {
        var daos = ServiceFixtures.daos();
        var config = new SystemConfig(5, 3, 30);
        var inventory = new TripInventoryService(daos.getTripDAO(), config);
        var passengers = new InventoryRequest(List.of(new SeatRequest(SeatCategory.DECK, 1)), List.of());
        var withVehicle = new InventoryRequest(passengers.seats(),
                List.of(new VehicleRequest(VehicleCategory.CAR, "XYZ-1", 0)));

        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(60));
        assertNotNull(inventory.hold("T1", withVehicle));
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(60).plusSeconds(1));
        assertEquals(BookingException.Reason.SALES_CLOSED,
                assertThrows(BookingException.class, () -> inventory.hold("T1", withVehicle)).reason());

        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(30));
        daos.getTripDAO().findById("T1").orElseThrow().refreshCheckIn(config);
        assertNotNull(inventory.hold("T1", passengers));
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(30).plusSeconds(1));
        assertEquals(BookingException.Reason.SALES_CLOSED,
                assertThrows(BookingException.class, () -> inventory.hold("T1", passengers)).reason());
    }

    @Test
    void adminHoldDurationAppliesToTheBookingInventoryAndPrice() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        var daos = ServiceFixtures.daos();
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", null, null, null, null));
        var config = new SystemConfig(12, 3, 30);
        var pricing = new TariffPricingService(daos.getTripDAO(), Map.of(), config::getReservationHoldMinutes);
        var lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO(), config),
                pricing, new ScriptedPaymentService(), new StandardRefundPolicy(config), config);
        var pending = lifecycle.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        var stored = daos.getBookingDAO().findById(pending.bookingCode()).orElseThrow();
        assertEquals(ServiceFixtures.NOW.plusMinutes(12), stored.getExpiresAt());
        assertEquals(stored.getExpiresAt(), pending.hold().expiresAt());
        assertEquals(stored.getExpiresAt(), pending.quote().validUntil());
    }

    @Test
    void downgradeAppliesRefundPolicyRateAndAdjacentSeatsAssigned() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusDays(2));
        InMemoryDAOFactory daos = new InMemoryDAOFactory();
        Route route = ServiceFixtures.route();
        Ship ship = new Ship("S2", "Κρήτη ΙΙ", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 3));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, 4));
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9), ship);
        daos.getTripDAO().save("T1", trip);
        Customer maria = new Customer("maria", "pw", "Μαρία", "m@tuc.gr", null, null, ChannelType.IN_APP);
        daos.getUserDAO().save("maria", maria);
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO());
        TariffPricingService pricing = new TariffPricingService(daos.getTripDAO());
        BookingLifecycleService bookings = new BookingLifecycleService(daos, inventory, pricing,
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy());

        PendingBooking pending = bookings.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Α", SeatCategory.NUMBERED_SEAT),
                        ServiceFixtures.adult("Β", SeatCategory.NUMBERED_SEAT)),
                List.of(), null));
        BookingConfirmation conf = bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        Booking stored = daos.getBookingDAO().findById(conf.bookingCode()).orElseThrow();
        assertEquals("1A", ((PassengerTicket) stored.getTickets().get(0)).getSeatNumber());
        assertEquals("1B", ((PassengerTicket) stored.getTickets().get(1)).getSeatNumber());

        // 2 days before departure -> 50% fare refund on downgrade from 50 to 40 = -5.00
        PriceDifference midDiff = bookings.quoteCategoryChange(conf.bookingCode(), conf.ticketNumbers().get(0),
                SeatCategory.DECK);
        assertEquals(new BigDecimal("-5.00"), midDiff.amountDue());

        // < 24h before departure -> 0% fare refund on downgrade = 0.00
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusHours(5));
        PriceDifference lateDiff = bookings.quoteCategoryChange(conf.bookingCode(), conf.ticketNumbers().get(0),
                SeatCategory.DECK);
        assertEquals(new BigDecimal("0.00"), lateDiff.amountDue());
    }

    @Test
    void passengerCategoryChangeWorksAndValidatesCompanion() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        Customer maria = new Customer("maria", "pw", "Μαρία", "m@tuc.gr", null, null, ChannelType.IN_APP);
        daos.getUserDAO().save("maria", maria);
        BookingLifecycleService bookings = new BookingLifecycleService(daos,
                new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy());

        PendingBooking pending = bookings.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        BookingConfirmation conf = bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));

        // Cannot become INFANT without adult companion
        assertThrows(BookingException.class, () -> bookings.quotePassengerCategoryChange(
                conf.bookingCode(), conf.ticketNumbers().get(0), PassengerCategory.INFANT, null));

        // ADULT -> STUDENT (25% off 40 = 10; 4 days before departure = 50% rate -> 5.00 refund)
        PriceDifference diff = bookings.quotePassengerCategoryChange(
                conf.bookingCode(), conf.ticketNumbers().get(0), PassengerCategory.STUDENT, "STU-1");
        assertEquals(new BigDecimal("-5.00"), diff.amountDue());
        bookings.changePassengerCategory(conf.bookingCode(), conf.ticketNumbers().get(0),
                PassengerCategory.STUDENT, "STU-1", diff.amountDue());

        PassengerTicket updated = (PassengerTicket) daos.getBookingDAO().findById(conf.bookingCode()).orElseThrow()
                .getTickets().get(0);
        assertEquals(PassengerCategory.STUDENT, updated.getPassengerCategory());
        assertEquals("STU-1", updated.getDiscountDocumentNumber());
    }

    @Test
    void weatherStateSurvivesRestartAndRetriesFailedRefundsAndBlocksPortDepart(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 5, 18, 0));
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", LocalDateTime.of(2027, 7, 5, 21, 0),
                LocalDateTime.of(2027, 7, 6, 6, 0), route.getDefaultShip());
        daos.getPortDAO().save(route.getDeparturePort().getPortCode(), route.getDeparturePort());
        daos.getPortDAO().save(route.getArrivalPort().getPortCode(), route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save(route.getRouteCode(), route);
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", "m@tuc.gr", null, null, ChannelType.IN_APP));
        daos.getUserDAO().save("staff", new PortStaff("staff", "pw", "PS1", route.getDeparturePort()));

        AtomicBoolean failRefund = new AtomicBoolean(true);
        PaymentService flakyPayments = new PaymentService() {
            @Override
            public PaymentReceipt charge(PaymentRequest req, UUID attempt) {
                return new PaymentReceipt("CH-" + attempt, req.bookingCode(), req.amount(),
                        req.method(), TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public RefundReceipt refund(RefundRequest req, UUID attempt) throws BookingException {
                if (failRefund.get()) {
                    throw new BookingException("Down", BookingException.Reason.PAYMENT_FAILED);
                }
                return new RefundReceipt("RF-" + attempt, req.bookingCode(), req.amount(),
                        TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public boolean hasNoPaymentEffect(UUID attempt) {
                return true;
            }
        };

        SystemConfig cfg = new SystemConfig(5, 3, 30);
        TripInventoryService inv = new TripInventoryService(daos.getTripDAO(), cfg);
        BookingLifecycleService bookings = new BookingLifecycleService(daos, inv,
                new TariffPricingService(daos.getTripDAO()), flakyPayments, new StandardRefundPolicy(cfg), cfg);
        PendingBooking pending = bookings.createBooking(new BookingRequest("T1", "R1",
                LocalDate.of(2027, 7, 5), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));

        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of());
        WeatherDisruptionService weather = new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier, bookings, cfg);
        weather.configurePersistence(daos.weatherState().orElse(null), daos::saveWeatherState);
        weather.configureOutbox(daos.getPendingServiceCallDAO());

        // 1. Apply ban -> DELAYED to 22:00, then simulate restart before revision!
        WeatherBulletin ban = new WeatherBulletin("B1", "CHQ", LocalDateTime.of(2027, 7, 5, 18, 0),
                WeatherBulletinKind.SAILING_BAN, LocalDateTime.of(2027, 7, 5, 20, 0),
                LocalDateTime.of(2027, 7, 5, 22, 0), null, null);
        weather.applyBulletin(ban);
        assertEquals(TripStatus.DELAYED, trip.getStatus());

        // Simulate restart
        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        TripInventoryService inv2 = new TripInventoryService(reloaded.getTripDAO(), cfg);
        BookingLifecycleService bookings2 = new BookingLifecycleService(reloaded, inv2,
                new TariffPricingService(reloaded.getTripDAO()), flakyPayments, new StandardRefundPolicy(cfg), cfg);
        TripNotifier notifier2 = new TripNotifier(reloaded.getBookingDAO(), reloaded.getNotificationDAO(), Map.of());
        WeatherDisruptionService weather2 = new WeatherDisruptionService(reloaded.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier2, bookings2, cfg);
        weather2.configurePersistence(reloaded.weatherState().orElse(null), reloaded::saveWeatherState);
        weather2.configureOutbox(reloaded.getPendingServiceCallDAO());

        WeatherBulletin lift = new WeatherBulletin("B2", "CHQ", LocalDateTime.of(2027, 7, 5, 18, 5),
                WeatherBulletinKind.SAILING_BAN, LocalDateTime.of(2027, 7, 5, 19, 0),
                LocalDateTime.of(2027, 7, 5, 19, 30), null, "B1");
        weather2.applyBulletin(lift);
        Trip restoredTrip = reloaded.getTripDAO().findById("T1").orElseThrow();
        assertEquals(TripStatus.CHECK_IN_OPEN, restoredTrip.getStatus());

        // PortOperationsService blocks depart when weatherKnown is false
        weather2.setWeatherKnown(false);
        PortOperationsService portOps = new PortOperationsService(reloaded, () -> "staff", cfg, weather2::isWeatherKnown);
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 5, 21, 5));
        assertThrows(IllegalStateException.class, () -> portOps.depart("T1"));

        // Cancelled trip failed refund is recorded in PendingServiceCallDAO and retried
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 5, 19, 0));
        WeatherBulletin longBan = new WeatherBulletin("B3", "CHQ", LocalDateTime.of(2027, 7, 5, 19, 0),
                WeatherBulletinKind.SAILING_BAN, LocalDateTime.of(2027, 7, 5, 20, 0),
                LocalDateTime.of(2027, 7, 6, 2, 0), null, null);
        weather2.applyBulletin(longBan);
        assertEquals(List.of(pending.bookingCode()), weather2.getFailedRefunds());
        assertEquals(ServiceCallStatus.PENDING,
                reloaded.getPendingServiceCallDAO().findById("WEATHER-REFUND-" + pending.bookingCode())
                        .orElseThrow().getStatus());

        failRefund.set(false);
        List<String> recovered = weather2.retryFailedRefunds();
        assertEquals(List.of(pending.bookingCode()), recovered);
        assertTrue(weather2.getFailedRefunds().isEmpty());
        assertEquals(ServiceCallStatus.SUCCEEDED,
                reloaded.getPendingServiceCallDAO().findById("WEATHER-REFUND-" + pending.bookingCode())
                        .orElseThrow().getStatus());
    }

    @Test
    void agencyRejectsChildWithInfantAndClawsBackGroup10To9() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        InMemoryDAOFactory daos = new InMemoryDAOFactory();
        Route route = ServiceFixtures.route();
        Ship ship = new Ship("S3", "Κρήτη ΙΙ", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 20));
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE, ServiceFixtures.DEPARTURE.plusHours(9), ship);
        daos.getTripDAO().save("T1", trip);
        Agency agency = new Agency("AEG", "Aegean", "aeg@tuc.gr", "123456789",
                new BigDecimal("10.00"), Boolean.TRUE, new AgencyWallet(BigDecimal.ZERO, new BigDecimal("10000.00")));
        daos.getAgencyDAO().save("AEG", agency);
        AgencyRequestService service = new AgencyRequestService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()), new StandardRefundPolicy(), new ArrivalOrderPolicy());

        // Child + Infant without Adult -> rejected
        AgencyRequest r1 = req("R-1", agency, AgencyRequestType.BOOK, new AgencyRequestDetails("REF-1", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 1, null, null, null, null, null, null, null));
        AgencyRequest r2 = req("R-2", agency, AgencyRequestType.ISSUE, new AgencyRequestDetails("REF-1", null, null,
                null, 0, List.of(
                        new Passenger(1, "Παιδί", LocalDate.of(2019, 1, 1), "ID1", PassengerCategory.CHILD, null, 0, null),
                        new Passenger(2, "Βρέφος", LocalDate.of(2026, 1, 1), "ID2", PassengerCategory.INFANT, null, null, null)),
                null, null, null, null, null, null));
        List<AgencyRequestResult> childInfant = service.process(List.of(r1, r2));
        assertEquals(AgencyRequestResult.Status.REJECTED, childInfant.get(1).status());

        // 10 adults -> 20% group discount; cancel 1 -> 9 adults -> group discount clawed back!
        AgencyRequest r3 = req("R-3", agency, AgencyRequestType.BOOK, new AgencyRequestDetails("REF-10", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 10, 1)), null, 0, null, null, null, null, null, null, null));
        List<Passenger> ten = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            ten.add(new Passenger(i, "Επιβάτης " + i, LocalDate.of(1990, 1, 1), "ID" + i,
                    PassengerCategory.ADULT, null, 0, null));
        }
        AgencyRequest r4 = req("R-4", agency, AgencyRequestType.ISSUE, new AgencyRequestDetails("REF-10", null, null,
                null, 0, ten, null, null, null, null, null, null));
        service.process(List.of(r3, r4));
        // 10 * (40 - 8 + 2) = 340; minus 10% commission on 320 (32) = 308.00
        assertEquals(new BigDecimal("308.00"), agency.getWallet().getCurrentDebt());

        AgencyRequest r5 = req("R-5", agency, AgencyRequestType.CANCEL, new AgencyRequestDetails("REF-10", null, null,
                null, 0, null, null, List.of(10), List.of(), null, null, null));
        AgencyRequestResult cancelRes = service.process(List.of(r5)).get(0);
        assertEquals(AgencyRequestResult.Status.ACCEPTED, cancelRes.status());
        // Cancelled 1 (4 days before departure -> 50%): 16 + 2 = 18.00, minus 10% comm on 16 (1.60) = 16.40 credit;
        // Clawback on 9 remaining: 9 * 8 = 72 gross, minus 10% comm (7.20) = 64.80 net clawback!
        // Net credit = 16.40 - 64.80 = -48.40 (debt increases by 48.40 -> 356.40)
        assertEquals(new BigDecimal("356.40"), agency.getWallet().getCurrentDebt());
    }

    @Test
    void smsFallsBackToEmailBeforeInApp() {
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        Customer maria = new Customer("maria", "pw", "Μαρία", "maria@tuc.gr", null, null, ChannelType.SMS);
        daos.getUserDAO().save("maria", maria);
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        Booking booking = new Booking("BK1", trip, ServiceFixtures.NOW, ServiceFixtures.NOW.plusMinutes(5));
        maria.addBooking(booking);
        PassengerTicket t = new PassengerTicket("T1", "Μαρία", "ID1", PassengerCategory.ADULT, SeatCategory.DECK);
        t.setPrice(new BigDecimal("40"), BigDecimal.ZERO, new BigDecimal("2"), new BigDecimal("1.50"));
        booking.addTicket(t);
        booking.confirmForAgency();
        daos.getBookingDAO().save("BK1", booking);

        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of(
                ChannelType.EMAIL, n -> { },
                ChannelType.SMS, n -> { },
                ChannelType.IN_APP, n -> { }));
        List<Notification> sent = notifier.notifyPassengers(trip, "Δοκιμή");
        assertEquals(1, sent.size());
        assertEquals(ChannelType.EMAIL, sent.get(0).getChannel());
    }

    @Test
    void bookingControllerBlocksOpenDuringInFlightConfirmAcrossResetSession() throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        BookingService stub = new BookingService() {
            @Override
            public PendingBooking createBooking(BookingRequest request) {
                throw new UnsupportedOperationException();
            }

            @Override
            public BookingConfirmation confirmBooking(String bookingCode, PaymentRequest payment) {
                entered.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) { }
                return new BookingConfirmation(bookingCode, BookingStatus.CONFIRMED, List.of("T1"),
                        payment.amount(), LocalDateTime.now());
            }

            @Override
            public gr.tuc.tuclines.interfaces.CancellationQuote cancelBooking(String code, List<String> t) {
                throw new UnsupportedOperationException();
            }

            @Override
            public BookingSummary renamePassenger(String c, String t, String n) {
                throw new UnsupportedOperationException();
            }

            @Override
            public PriceDifference quoteCategoryChange(String c, String t, SeatCategory s) {
                throw new UnsupportedOperationException();
            }

            @Override
            public BookingSummary changeCategory(PriceDifference p) {
                throw new UnsupportedOperationException();
            }

            @Override
            public void reconcilePayment(String bookingCode) { }
        };
        BookingController[] holder = new BookingController[1];
        var sel = new TripSearchPanel.Selection("T1", "CHQ", "PIR", LocalDate.of(2027, 7, 5));
        SwingUtilities.invokeAndWait(() -> {
            try {
                var panel = new BookingPanel();
                var controller = new BookingController(panel, stub, ignored -> "R1", "cust");
                holder[0] = controller;
                controller.open(sel);
                var field = BookingController.class.getDeclaredField("pending");
                field.setAccessible(true);
                field.set(controller, new PendingBooking("BK1", "cust",
                        new gr.tuc.tuclines.interfaces.Hold("H1", "T1", LocalDateTime.now(), LocalDateTime.now().plusMinutes(5)),
                        new gr.tuc.tuclines.interfaces.PriceQuote(BigDecimal.TEN, BigDecimal.TEN, BigDecimal.ZERO,
                                BigDecimal.ZERO, BigDecimal.ZERO, List.of(), List.of(), LocalDateTime.now().plusMinutes(5))));
                controller.confirm(PaymentMethodType.CARD);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        assertTrue(entered.await(3, TimeUnit.SECONDS));
        try {
            SwingUtilities.invokeAndWait(() -> {
                holder[0].resetSession();
                assertThrows(IllegalStateException.class, () -> holder[0].open(sel));
            });
        } finally {
            release.countDown();
        }
    }

    @Test
    void reportingPendingCallsAndFleetSettingsWork() throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        Port chq = daos.getTripDAO().findById("T1").orElseThrow().getRoute().getDeparturePort();
        daos.getPortDAO().save("CHQ", chq);
        daos.getAgencyDAO().save("AEG", new Agency("AEG", "Aegean", "aeg@tuc.gr", "123456789",
                new BigDecimal("8.00"), Boolean.TRUE, new AgencyWallet(new BigDecimal("5000"), BigDecimal.ZERO)));
        SystemConfig cfg = new SystemConfig(5, 3, 30);

        FleetAdministrationService fleet = new FleetAdministrationService(daos,
                new TripInventoryService(daos.getTripDAO(), cfg), () -> "admin", cfg);
        fleet.updatePortFee("CHQ", new BigDecimal("4.50"));
        assertEquals(new BigDecimal("4.50"), daos.getPortDAO().findById("CHQ").orElseThrow().getPortFee());
        fleet.updateSystemConfig(new FleetAdministrationService.ConfigSpec(10, 4, 25, 35, 70, 120));
        assertEquals(70, cfg.getVehicleSalesCloseMinutes());
        assertEquals(120, cfg.getFreeCancelDelayMinutes());

        ReportingService reporting = new ReportingService(daos, () -> "admin");
        ReportingService.ReportBundle bundle = reporting.generate();
        assertEquals(1, bundle.trips().size());
        assertEquals(1, bundle.agencies().size());
    }

    @Test
    void tripSearchPanelFiltersPassengersAndShowsDetailsColumns() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var panel = new TripSearchPanel(List.of("CHQ", "PIR"), LocalDate.of(2027, 7, 5));
            panel.setTripDetailsResolver(code -> new TripSearchPanel.TripDetails("Κύδων", "05/07 21:00", "06/07 06:00", "35,00 €"));
            var minPass = find(panel, "minPassengers", JSpinner.class);
            var nextDay = find(panel, "includeNextDay", JCheckBox.class);
            minPass.setValue(5);
            nextDay.setSelected(true);
            assertTrue(panel.isIncludeNextDay());

            panel.showResults(List.of(
                    new Availability("T-SMALL", Map.of(SeatCategory.DECK, 2), Map.of(), true),
                    new Availability("T-BIG", Map.of(SeatCategory.DECK, 10), Map.of(), true)),
                    LocalDate.of(2027, 7, 5));
            var table = find(panel, "tripResults", JTable.class);
            assertEquals(1, table.getRowCount());
            assertEquals("T-BIG", table.getValueAt(0, 0));
            assertEquals("Κύδων", table.getValueAt(0, 9));
        });
    }

    @Test
    void tripCancelledAfterNoShowDoesNotRefundThePortFeeTwice() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", "m@tuc.gr", null, null, ChannelType.IN_APP));
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        List<BigDecimal> refunded = new ArrayList<>();
        PaymentService payments = new PaymentService() {
            @Override
            public PaymentReceipt charge(PaymentRequest req, UUID attempt) {
                return new PaymentReceipt("CH-" + attempt, req.bookingCode(), req.amount(),
                        req.method(), TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public RefundReceipt refund(RefundRequest req, UUID attempt) {
                refunded.add(req.amount());
                return new RefundReceipt("RF-" + attempt, req.bookingCode(), req.amount(),
                        TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public boolean hasNoPaymentEffect(UUID attempt) { return true; }
        };
        BookingLifecycleService bookings = new BookingLifecycleService(daos,
                new TripInventoryService(daos.getTripDAO(), cfg), new TariffPricingService(daos.getTripDAO()),
                payments, new StandardRefundPolicy(cfg), cfg);
        PendingBooking pending = bookings.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        BigDecimal paid = pending.quote().totalAmount();
        bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), paid, PaymentMethodType.CARD));

        // Κλείνει το check-in: NO_SHOW και επιστροφή λιμενικού τέλους.
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        trip.refreshCheckIn(cfg);
        bookings.synchronizeVoyageBookings(trip);
        assertEquals(List.of(ServiceFixtures.PORT_FEE), refunded);

        // Μετά ακυρώνεται το δρομολόγιο: επιστρέφεται μόνο ό,τι δεν έχει ήδη επιστραφεί.
        trip.cancel("Απαγόρευση απόπλου");
        assertEquals(List.of(), bookings.refundCancelledTrip(trip));
        assertEquals(paid, refunded.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @Test
    void noShowAtCheckInClosedRefundsPortFeesForCustomerAndAgency() throws BookingException {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        InMemoryDAOFactory daos = ServiceFixtures.daos();
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", "m@tuc.gr", null, null, ChannelType.IN_APP));
        Agency agency = new Agency("AEG", "Aegean", "aeg@tuc.gr", "123",
                new BigDecimal("10.00"), Boolean.TRUE, new AgencyWallet(BigDecimal.ZERO, new BigDecimal("5000")));
        daos.getAgencyDAO().save("AEG", agency);
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        TripInventoryService inv = new TripInventoryService(daos.getTripDAO(), cfg);
        TariffPricingService pricing = new TariffPricingService(daos.getTripDAO());
        List<BigDecimal> refundedToCustomer = new ArrayList<>();
        PaymentService payments = new PaymentService() {
            @Override
            public PaymentReceipt charge(PaymentRequest req, UUID attempt) {
                return new PaymentReceipt("CH-" + attempt, req.bookingCode(), req.amount(),
                        req.method(), TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public RefundReceipt refund(RefundRequest req, UUID attempt) {
                refundedToCustomer.add(req.amount());
                return new RefundReceipt("RF-" + attempt, req.bookingCode(), req.amount(),
                        TransactionStatus.SUCCEEDED, SystemClock.getInstance().now());
            }

            @Override
            public boolean hasNoPaymentEffect(UUID attempt) { return true; }
        };
        BookingLifecycleService bookings = new BookingLifecycleService(daos, inv, pricing, payments,
                new StandardRefundPolicy(cfg), cfg);
        AgencyRequestService agencySvc = new AgencyRequestService(daos, inv, pricing,
                new StandardRefundPolicy(cfg), new ArrivalOrderPolicy());
        bookings.setAgencyNoShowHandler(agencySvc::creditNoShowPortFees);

        PendingBooking pending = bookings.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));

        AgencyRequest r1 = req("R1", agency, AgencyRequestType.BOOK, new AgencyRequestDetails("REF-NS", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 0, null, null, null, null, null, null, null));
        AgencyRequest r2 = req("R2", agency, AgencyRequestType.ISSUE, new AgencyRequestDetails("REF-NS", null, null, null,
                0, List.of(new Passenger(1, "Πρακτορείο", LocalDate.of(1990, 1, 1), "ID9",
                        PassengerCategory.ADULT, null, 0, null)), null, null, null, null, null, null));
        agencySvc.process(List.of(r1, r2));
        BigDecimal debtBeforeNoShow = agency.getWallet().getCurrentDebt();

        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        Trip trip = daos.getTripDAO().findById("T1").orElseThrow();
        trip.refreshCheckIn(cfg);
        assertEquals(TripStatus.CHECK_IN_CLOSED, trip.getStatus());
        bookings.synchronizeVoyageBookings(trip);

        assertEquals(TicketStatus.NO_SHOW, daos.getBookingDAO().findById(pending.bookingCode()).orElseThrow()
                .getTickets().get(0).getStatus());
        assertEquals(List.of(ServiceFixtures.PORT_FEE), refundedToCustomer);
        assertEquals(debtBeforeNoShow.subtract(ServiceFixtures.PORT_FEE), agency.getWallet().getCurrentDebt());
    }

    @Test
    void agencyOutboxPersistsAcrossRestartAndSimulationResetRestoresDelayedTrips(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 5, 10, 0));
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", LocalDateTime.of(2027, 7, 5, 21, 0),
                LocalDateTime.of(2027, 7, 6, 6, 0), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        Agency agency = new Agency("AEG", "Aegean", "aeg@tuc.gr", "123",
                new BigDecimal("10.00"), Boolean.TRUE, new AgencyWallet(BigDecimal.ZERO, new BigDecimal("5000")));
        daos.getAgencyDAO().save("AEG", agency);

        AgencyRequestService agencySvc = new AgencyRequestService(daos,
                new TripInventoryService(daos.getTripDAO()), new TariffPricingService(daos.getTripDAO()),
                new StandardRefundPolicy(), new ArrivalOrderPolicy());
        AgencyRequest r1 = req("R-OUTBOX", agency, AgencyRequestType.BOOK, new AgencyRequestDetails("REF-OB", "T1",
                List.of(new Accommodation(SeatCategory.DECK, 1, 1)), null, 0, null, null, null, null, null, null, null));
        agencySvc.process(List.of(r1));

        // Simulate restart before checkpoint / postResults
        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        AgencyRequestService reloadedAgency = new AgencyRequestService(reloaded,
                new TripInventoryService(reloaded.getTripDAO()), new TariffPricingService(reloaded.getTripDAO()),
                new StandardRefundPolicy(), new ArrivalOrderPolicy());
        assertEquals(1, reloadedAgency.pendingResults().size());
        assertEquals("R-OUTBOX", reloadedAgency.pendingResults().get(0).requestId());

        // SimulationRunner.reset() restores DELAYED trips
        Trip rTrip = reloaded.getTripDAO().findById("T1").orElseThrow();
        rTrip.delay(rTrip.getDepartureDateTime().plusHours(1));
        assertEquals(TripStatus.DELAYED, rTrip.getStatus());
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        BookingLifecycleService bookings = new BookingLifecycleService(reloaded,
                new TripInventoryService(reloaded.getTripDAO(), cfg),
                new TariffPricingService(reloaded.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);
        WeatherDisruptionService weather = new WeatherDisruptionService(reloaded.getTripDAO(),
                new StandardWeatherPolicy(Set.of()),
                new TripNotifier(reloaded.getBookingDAO(), reloaded.getNotificationDAO(), Map.of()), bookings, cfg);
        SimulationRunner runner = new SimulationRunner(
                new ScenarioService() {
                    @Override public List<ScenarioInfo> listScenarios() { return List.of(); }
                    @Override public void selectScenario(String id, LocalDate anchor) { }
                    @Override public void resetRun() { }
                },
                (from, to) -> List.of(),
                weather, bookings, reloaded.getTripDAO(), cfg);
        runner.reset();
        assertEquals(TripStatus.SCHEDULED, rTrip.getStatus());
    }

    @Test
    void portOperationsBlocksDepartDuringGettingReadyTurnaroundAndPendingCallsPersist(@TempDir Path dir) {
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 5, 19, 30));
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        // Ship S1 has gettingReadyTime = 1h; previous trip arrived at 19:00 -> ready at 20:00
        Trip prev = route.scheduleTrip("T-PREV", LocalDateTime.of(2027, 7, 5, 10, 0),
                LocalDateTime.of(2027, 7, 5, 19, 0), route.getDefaultShip());
        prev.setStatus(TripStatus.COMPLETED);
        Trip next = route.scheduleTrip("T-NEXT", LocalDateTime.of(2027, 7, 5, 19, 30),
                LocalDateTime.of(2027, 7, 6, 4, 30), route.getDefaultShip());
        next.setStatus(TripStatus.CHECK_IN_CLOSED);
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T-PREV", prev);
        daos.getTripDAO().save("T-NEXT", next);
        daos.getUserDAO().save("staff", new PortStaff("staff", "pw", "PS1", route.getDeparturePort()));
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));

        PortOperationsService portOps = new PortOperationsService(daos, () -> "staff", new SystemConfig(5, 3, 30));
        assertThrows(IllegalStateException.class, () -> portOps.depart("T-NEXT"));

        // JsonPendingServiceCallDAO persists and PendingCallService marks resolved
        daos.getPendingServiceCallDAO().save("C1", new gr.tuc.tuclines.model.operations.PendingServiceCall(
                "C1", gr.tuc.tuclines.model.operations.ExternalService.PAYMENT_GATEWAY,
                "RECONCILE_PAYMENT", "BK999", 0, SystemClock.getInstance().now(), ServiceCallStatus.PENDING));
        JsonDAOFactory reloaded = new JsonDAOFactory(dir);
        assertEquals(1, reloaded.getPendingServiceCallDAO().findAll().size());
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        BookingLifecycleService bookings = new BookingLifecycleService(reloaded,
                new TripInventoryService(reloaded.getTripDAO(), cfg),
                new TariffPricingService(reloaded.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);
        TripNotifier notifier = new TripNotifier(reloaded.getBookingDAO(), reloaded.getNotificationDAO(), Map.of());
        WeatherDisruptionService weather = new WeatherDisruptionService(reloaded.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier, bookings, cfg);
        PendingCallService pcs = new PendingCallService(reloaded, () -> "admin", bookings, weather, notifier, null);
        pcs.markResolved("C1");
        assertEquals(ServiceCallStatus.SUCCEEDED,
                reloaded.getPendingServiceCallDAO().findById("C1").orElseThrow().getStatus());
    }

    @Test
    void businessRulesAndCrashRecoveryRegressionChecks(@TempDir Path dir) throws Exception {
        // 1. Ship rejects negative gettingReadyTime
        assertThrows(IllegalArgumentException.class,
                () -> new Ship("NEG", "Test", Duration.ofMinutes(-1)));

        // 2. BR-14 real DOB enforced on passenger category change, BR-010 hold capped at sales close,
        // and FR-18 numbered seats ignore expired PENDING holds and prefer same-row consecutive seats
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(32));
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        route.getDefaultShip().getSeatCapacities().stream()
                .filter(c -> c.getSeatCategory() == SeatCategory.NUMBERED_SEAT)
                .forEach(c -> c.setTotalSeats(8));
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE,
                ServiceFixtures.DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        Customer customer = new Customer("cust", "pw", "Γιάννης", null, null, null, null);
        daos.getUserDAO().save("cust", customer);
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        BookingLifecycleService svc = new BookingLifecycleService(daos,
                new TripInventoryService(daos.getTripDAO(), cfg),
                new TariffPricingService(daos.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);

        PendingBooking capped = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "cust",
                List.of(ServiceFixtures.adult("Γιάννης", SeatCategory.NUMBERED_SEAT)), List.of(), null));
        // 32 minutes before departure, 5-min hold is capped at passenger sales close (T-30 = 20:30)
        assertEquals(ServiceFixtures.DEPARTURE.minusMinutes(30), capped.hold().expiresAt());
        Booking cappedEntity = daos.getBookingDAO().findById(capped.bookingCode()).orElseThrow();
        assertEquals("1A", ((PassengerTicket) cappedEntity.getTickets().get(0)).getSeatNumber());

        // After T-29, capped hold expired; a new booking earlier at T-40 (new trip T2) should ignore expired holds
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(40));
        PendingBooking p1 = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "cust",
                List.of(ServiceFixtures.adult("Α1", SeatCategory.NUMBERED_SEAT)), List.of(), null));
        PendingBooking p2 = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "cust",
                List.of(ServiceFixtures.adult("Α2", SeatCategory.NUMBERED_SEAT),
                        ServiceFixtures.adult("Α3", SeatCategory.NUMBERED_SEAT),
                        ServiceFixtures.adult("Α4", SeatCategory.NUMBERED_SEAT)), List.of(), null));
        Booking b2 = daos.getBookingDAO().findById(p2.bookingCode()).orElseThrow();
        // Should take 1C, 1D (or 2A..2C same-row!) rather than wrapping 1D -> 2A
        List<String> seats = b2.getTickets().stream()
                .map(t -> ((PassengerTicket) t).getSeatNumber()).toList();
        assertEquals(List.of("2A", "2B", "2C"), seats);

        BookingConfirmation conf = svc.confirmBooking(p1.bookingCode(),
                new PaymentRequest(p1.bookingCode(), p1.quote().totalAmount(), PaymentMethodType.CARD));
        // Adult DOB (1990-01-01) cannot be converted to CHILD
        assertThrows(BookingException.class, () -> svc.quotePassengerCategoryChange(
                conf.bookingCode(), conf.ticketNumbers().get(0), PassengerCategory.CHILD, null));

        // 3. WeatherDisruptionService.reconcileCancelledTrips heals unrefunded bookings on CANCELLED trip
        trip.cancel("Καιρός");
        daos.getTripDAO().save("T1", trip);
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of());
        WeatherDisruptionService weather = new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier, svc, cfg);
        weather.reconcileCancelledTrips();
        assertEquals(BookingStatus.CANCELLED, daos.getBookingDAO().findById(conf.bookingCode()).orElseThrow().getStatus());
    }

    @Test
    void crossReviewRegressionFixesWorkEndToEnd(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        route.getDefaultShip().getSeatCapacities().stream()
                .filter(c -> c.getSeatCategory() == SeatCategory.DECK)
                .forEach(c -> c.setTotalSeats(15));
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE,
                ServiceFixtures.DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        Customer maria = new Customer("maria", "pw", "Μαρία", null, null, null, null);
        maria.addPaymentMethod(new PaymentMethod(PaymentMethodType.CARD, "4111-1111-1111-4242", true));
        daos.getUserDAO().save("maria", maria);

        // NFR-011: legacy unmasked card in JSON is masked on reload
        Customer reloadedMaria = (Customer) new JsonDAOFactory(dir).getUserDAO().findById("maria").orElseThrow();
        assertEquals("•••• 4242", reloadedMaria.getPaymentMethods().get(0).getDetails());

        SystemConfig cfg = new SystemConfig(5, 3, 30);
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO(), cfg);
        TariffPricingService pricing = new TariffPricingService(daos.getTripDAO(), Map.of("FIX20",
                new DiscountRule("FIX20", DiscountType.PROMO_FIXED_AMOUNT, BigDecimal.ZERO, new BigDecimal("20.00"))));
        BookingLifecycleService svc = new BookingLifecycleService(daos, inventory, pricing,
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);

        // 10 -> 9 with fixed coupon €20 retains €18 (9 * €2), not €20
        List<PassengerRequest> ten = new java.util.ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ten.add(ServiceFixtures.adult("Επιβάτης " + i, SeatCategory.DECK));
        }
        PendingBooking group = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria", ten, List.of(), "FIX20"));
        BookingConfirmation groupConf = svc.confirmBooking(group.bookingCode(),
                new PaymentRequest(group.bookingCode(), group.quote().totalAmount(), PaymentMethodType.CARD));
        var q9 = svc.previewCancellation(groupConf.bookingCode(),
                List.of(groupConf.ticketNumbers().get(0)));
        assertEquals(new BigDecimal("55.00"), q9.extraCharge());

        // FR-41: 2 passengers in 1 2-bed cabin gives 100.0% occupancy (not 200.0%)
        PendingBooking cabinPending = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Κ1", SeatCategory.CABIN_2_BED),
                        ServiceFixtures.adult("Κ2", SeatCategory.CABIN_2_BED)), List.of(), null));
        svc.confirmBooking(cabinPending.bookingCode(),
                new PaymentRequest(cabinPending.bookingCode(), cabinPending.quote().totalAmount(), PaymentMethodType.CARD));
        ReportingService reporting = new ReportingService(daos, () -> "admin");
        var reportRow = reporting.generate().trips().get(0);
        // S1 capacity: 15 DECK + 2 NUMBERED + 1*2 CABIN_2_BED = 19 berths
        assertEquals(19, reportRow.capacity());

        // Unpaid PENDING booking on the same trip (created before sales close)
        PendingBooking unpaid = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Εκκρεμής", SeatCategory.DECK)), List.of(), null));

        // Agency NO_SHOW on tripCancelled credits remaining fare & marks booking CANCELLED
        Agency ag = new Agency("AG1", "Πρακτορείο", null, "AG1", new BigDecimal("8.00"), true,
                new AgencyWallet(null, new BigDecimal("500.00")));
        daos.getAgencyDAO().save("AG1", ag);
        AgencyRequestService agencies = new AgencyRequestService(daos, inventory, pricing,
                new StandardRefundPolicy(cfg), new ArrivalOrderPolicy());
        AgencyRequest bookReq = req("AG-B1", ag, AgencyRequestType.BOOK, new AgencyRequestDetails(
                "REF-NS-1", "T1", List.of(new AgencyRequestDetails.Accommodation(SeatCategory.DECK, 2, 1)),
                null, 0, null, null, null, null, null, null, null));
        var bookRes = agencies.process(List.of(bookReq)).get(0);
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.ACCEPTED, bookRes.status(),
                () -> "Book reason: " + bookRes.reason());
        AgencyRequest issueReq = req("AG-I1", ag, AgencyRequestType.ISSUE, new AgencyRequestDetails(
                "REF-NS-1", null, null, null, 0, List.of(
                        new AgencyRequestDetails.Passenger(1, "Π1", LocalDate.of(1990, 1, 1),
                                "ID1", PassengerCategory.ADULT, null, 0, null),
                        new AgencyRequestDetails.Passenger(2, "Π2", LocalDate.of(1990, 1, 1),
                                "ID2", PassengerCategory.ADULT, null, 0, null)),
                null, null, null, null, null, null));
        var issueRes = agencies.process(List.of(issueReq)).get(0);
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.ACCEPTED, issueRes.status(),
                () -> "Reason: " + issueRes.reason());
        Booking agBooking = daos.getBookingDAO().findById(issueRes.bookingCode()).orElseThrow();
        // Close check-in -> both become NO_SHOW & port fees credited
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        trip.refreshCheckIn(cfg);
        agBooking.boardingListFinalized();
        agencies.creditNoShowPortFees(agBooking, agBooking.getTickets());

        // Cancel trip -> agency booking becomes CANCELLED, wallet debt returns to 0.00, unpaid PENDING becomes EXPIRED
        TripNotifier notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of());
        WeatherDisruptionService weather = new WeatherDisruptionService(daos.getTripDAO(),
                new StandardWeatherPolicy(Set.of()), notifier, svc, cfg);
        TripCancellationService cancelSvc = new TripCancellationService(daos, () -> "admin", weather, agencies);
        cancelSvc.cancel("T1", "Τεχνικό πρόβλημα");

        assertEquals(BookingStatus.CANCELLED, daos.getBookingDAO().findById(agBooking.getBookingCode()).orElseThrow().getStatus());
        assertEquals(0, daos.getAgencyDAO().findById("AG1").orElseThrow().getWallet().getCurrentDebt().compareTo(BigDecimal.ZERO));
        assertEquals(BookingStatus.EXPIRED, daos.getBookingDAO().findById(unpaid.bookingCode()).orElseThrow().getStatus());
    }

    @Test
    void refundCancelledTripHandlesUntrackedPendingAndAdminPanelClearsEmptyStatus(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE,
                ServiceFixtures.DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        Customer maria = new Customer("maria", "pw", "Μαρία", null, null, null, null);
        daos.getUserDAO().save("maria", maria);

        SystemConfig cfg = new SystemConfig(5, 3, 30);
        TripInventoryService inventory = new TripInventoryService(daos.getTripDAO(), cfg);
        TariffPricingService pricing = new TariffPricingService(daos.getTripDAO());
        BookingLifecycleService svc = new BookingLifecycleService(daos, inventory, pricing,
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy(cfg), cfg);

        PendingBooking confP = svc.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Κ1", SeatCategory.DECK)), List.of(), null));
        svc.confirmBooking(confP.bookingCode(),
                new PaymentRequest(confP.bookingCode(), confP.quote().totalAmount(), PaymentMethodType.CARD));

        // Untracked PENDING booking saved directly in DAO (not in svc.tracking)
        Booking untrackedPending = new Booking("BK-UNTRACKED", trip, ServiceFixtures.NOW,
                ServiceFixtures.NOW.plusMinutes(5));
        maria.addBooking(untrackedPending);
        daos.getBookingDAO().save("BK-UNTRACKED", untrackedPending);

        trip.cancel("Τεχνική βλάβη");
        daos.getTripDAO().save("T1", trip);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> svc.refundCancelledTrip(trip));
        assertEquals(BookingStatus.EXPIRED, daos.getBookingDAO().findById("BK-UNTRACKED").orElseThrow().getStatus());
        assertEquals(BookingStatus.CANCELLED, daos.getBookingDAO().findById(confP.bookingCode()).orElseThrow().getStatus());

        // AdminOperationsPanel clears empty status on subsequent non-empty data
        daos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        JsonDAOFactory emptyDaos = new JsonDAOFactory(dir.resolve("empty-rep"));
        emptyDaos.getUserDAO().save("admin", new Admin("admin", "pw", "A1"));
        var emptyReport = new ReportingService(emptyDaos, () -> "admin").generate();
        var nonEmptyReport = new ReportingService(daos, () -> "admin").generate();
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            var panel = new gr.tuc.tuclines.view.AdminOperationsPanel();
            panel.showData(emptyReport, List.of());
            assertTrue(find(panel, "adminOpsStatus", javax.swing.JLabel.class).getText().contains("Δεν βρέθηκαν"));
            panel.showData(nonEmptyReport, List.of());
            assertTrue(find(panel, "adminOpsStatus", javax.swing.JLabel.class).getText().isBlank());
        });
    }

    @Test
    void recoveredCancellationFinalizesAfterCheckInCloseAndRestart(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE,
                ServiceFixtures.DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);
        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία", null, null, null, null));

        SystemConfig cfg = new SystemConfig(5, 3, 30);
        var failThenSucceed = new gr.tuc.tuclines.interfaces.PaymentService() {
            boolean failRefund = true;
            final gr.tuc.tuclines.service.stub.StubPaymentService delegate =
                    new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock());
            @Override public String origin(PaymentMethodType m) { return delegate.origin(m); }
            @Override public gr.tuc.tuclines.interfaces.PaymentReceipt charge(PaymentRequest r, UUID id) throws BookingException {
                return delegate.charge(r, id);
            }
            @Override public gr.tuc.tuclines.interfaces.RefundReceipt refund(gr.tuc.tuclines.interfaces.RefundRequest r, UUID id) throws BookingException {
                if (failRefund) throw new BookingException("Timeout", BookingException.Reason.PAYMENT_UNRESOLVED);
                return delegate.refund(r, id);
            }
            @Override public boolean hasNoPaymentEffect(UUID id) { return false; }
        };

        TripInventoryService inv1 = new TripInventoryService(daos.getTripDAO(), cfg);
        BookingLifecycleService svc1 = new BookingLifecycleService(daos, inv1,
                new TariffPricingService(daos.getTripDAO()), failThenSucceed, new StandardRefundPolicy(cfg), cfg);
        PendingBooking p = svc1.createBooking(new BookingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(), "maria",
                List.of(ServiceFixtures.adult("Μαρία", SeatCategory.DECK)), List.of(), null));
        BookingConfirmation c = svc1.confirmBooking(p.bookingCode(),
                new PaymentRequest(p.bookingCode(), p.quote().totalAmount(), PaymentMethodType.CARD));
        assertThrows(BookingException.class, () -> svc1.cancelBooking(c.bookingCode(), List.of()));

        // Check-in closes -> ticket becomes NO_SHOW before reconciliation
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusMinutes(10));
        trip.refreshCheckIn(cfg);
        Booking stored = daos.getBookingDAO().findById(c.bookingCode()).orElseThrow();
        stored.boardingListFinalized();
        daos.getBookingDAO().save(c.bookingCode(), stored);

        // Restart with fresh DAOs/service and provider confirming refund
        failThenSucceed.failRefund = false;
        JsonDAOFactory daos2 = new JsonDAOFactory(dir);
        TripInventoryService inv2 = new TripInventoryService(daos2.getTripDAO(), cfg);
        BookingLifecycleService svc2 = new BookingLifecycleService(daos2, inv2,
                new TariffPricingService(daos2.getTripDAO()), failThenSucceed, new StandardRefundPolicy(cfg), cfg);
        svc2.reconcileBookingPayment(c.bookingCode());

        Booking reconciled = daos2.getBookingDAO().findById(c.bookingCode()).orElseThrow();
        assertEquals(BookingStatus.CANCELLED, reconciled.getStatus());
        assertFalse(reconciled.isPaymentUnresolved());
        assertEquals(TicketStatus.CANCELLED, reconciled.getTickets().get(0).getStatus());
    }

    @Test
    void agencyGroupCancellationClawbackRespectsCreditLimit(@TempDir Path dir) throws Exception {
        SystemClock.getInstance().setTime(ServiceFixtures.DEPARTURE.minusHours(12));
        JsonDAOFactory daos = new JsonDAOFactory(dir);
        Route route = ServiceFixtures.route();
        route.getDefaultShip().getSeatCapacities().stream()
                .filter(c -> c.getSeatCategory() == SeatCategory.DECK)
                .forEach(c -> c.setTotalSeats(15));
        Trip trip = route.scheduleTrip("T1", ServiceFixtures.DEPARTURE,
                ServiceFixtures.DEPARTURE.plusHours(9), route.getDefaultShip());
        daos.getPortDAO().save("CHQ", route.getDeparturePort());
        daos.getPortDAO().save("PIR", route.getArrivalPort());
        daos.getShipDAO().save(route.getDefaultShip().getShipId(), route.getDefaultShip());
        daos.getRouteDAO().save("R1", route);
        daos.getTripDAO().save("T1", trip);

        // 10 adults with 20% group discount + 8% commission -> net = 10*(32*0.92 + 2) = 314.40
        // Set creditLimit = 320.00 so remaining headroom is only 5.60.
        Agency ag = new Agency("AG1", "Πρακτορείο", null, "AG1", new BigDecimal("8.00"), true,
                new AgencyWallet(BigDecimal.ZERO, new BigDecimal("320.00")));
        daos.getAgencyDAO().save("AG1", ag);
        SystemConfig cfg = new SystemConfig(5, 3, 30);
        TripInventoryService inv = new TripInventoryService(daos.getTripDAO(), cfg);
        AgencyRequestService agencies = new AgencyRequestService(daos, inv,
                new TariffPricingService(daos.getTripDAO()), new StandardRefundPolicy(cfg), new ArrivalOrderPolicy());

        agencies.process(List.of(req("B1", ag, AgencyRequestType.BOOK, new AgencyRequestDetails(
                "REF-CL", "T1", List.of(new AgencyRequestDetails.Accommodation(SeatCategory.DECK, 10, 1)),
                null, 0, null, null, null, null, null, null, null))));
        List<AgencyRequestDetails.Passenger> pax = new java.util.ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            pax.add(new AgencyRequestDetails.Passenger(i, "Π" + i, LocalDate.of(1990, 1, 1),
                    "ID" + i, PassengerCategory.ADULT, null, 0, null));
        }
        var iss = agencies.process(List.of(req("I1", ag, AgencyRequestType.ISSUE, new AgencyRequestDetails(
                "REF-CL", null, null, null, 0, pax, null, null, null, null, null, null)))).get(0);
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.ACCEPTED, iss.status());
        BigDecimal debtBeforeCancel = ag.getWallet().getCurrentDebt();

        // Cancelling 1 ticket <24h before departure refunds 2€ port fee but claws back 9*8*0.92 = 66.24€ -> netCredit < 0
        var cancelRes = agencies.process(List.of(req("C1", ag, AgencyRequestType.CANCEL, new AgencyRequestDetails(
                "REF-CL", null, null, null, 0, null, null, List.of(1), null, null, null, null)))).get(0);
        assertEquals(gr.tuc.tuclines.interfaces.AgencyRequestResult.Status.REJECTED, cancelRes.status());
        assertEquals(0, debtBeforeCancel.compareTo(ag.getWallet().getCurrentDebt()));
    }

    private static <T extends java.awt.Component> T find(java.awt.Container root, String name, Class<T> type) {
        T found = findOrNull(root, name, type);
        if (found == null) {
            throw new AssertionError("Missing component " + name);
        }
        return found;
    }

    private static <T extends java.awt.Component> T findOrNull(java.awt.Container root, String name, Class<T> type) {
        for (java.awt.Component c : root.getComponents()) {
            if (name.equals(c.getName()) && type.isInstance(c)) {
                return type.cast(c);
            }
            if (c instanceof java.awt.Container nested) {
                T found = findOrNull(nested, name, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static AgencyRequest req(String id, Agency agency, AgencyRequestType type, AgencyRequestDetails details) {
        AgencyRequest r = new AgencyRequest(id, type, BigDecimal.ONE, ServiceFixtures.NOW, AgencyRequestStatus.RECEIVED);
        agency.addRequest(r);
        r.setDetails(details);
        return r;
    }
}
