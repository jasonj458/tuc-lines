package gr.tuc.tuclines.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.integration.fake.FakeAgencyGateway;
import gr.tuc.tuclines.integration.fake.FakeScenarioService;
import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingException.Reason;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.interfaces.WeatherService;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.service.AgencyRequestService;
import gr.tuc.tuclines.service.FleetAdministrationService;
import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.service.TripInventoryService;
import gr.tuc.tuclines.service.WeatherDisruptionService;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.FleetAdministrationPanel;
import gr.tuc.tuclines.view.MyBookingsPanel;
import gr.tuc.tuclines.view.PortOperationsPanel;
import gr.tuc.tuclines.view.SimulationPanel;
import gr.tuc.tuclines.view.TripSearchPanel;

class DesktopControllersTest {

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void fleetAndPortControllersResetBusyAndIgnoreStaleResultsOnClose() throws Exception {
        var daos = new InMemoryDAOFactory();
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.valueOf(3));
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.valueOf(4));
        daos.getPortDAO().save("CHQ", chq);
        daos.getPortDAO().save("PIR", pir);
        Ship ship = new Ship("KYD", "Κύδων", Duration.ofMinutes(30));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 10));
        ship.addVehicleCapacity(new gr.tuc.tuclines.model.network.ShipVehicleCapacity(VehicleCategory.CAR, 5));
        daos.getShipDAO().save("KYD", ship);
        Route route = new Route("T101", LocalTime.of(21, 0), Duration.ofHours(6), "DAILY",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, chq, pir, ship);
        route.putRouteTariff(new gr.tuc.tuclines.model.network.RouteTariff(
                gr.tuc.tuclines.model.network.TariffCategoryType.SEAT, "DECK",
                gr.tuc.tuclines.model.network.Season.HIGH, BigDecimal.valueOf(35), null));
        daos.getRouteDAO().save("T101", route);
        daos.getUserDAO().save("admin", new Admin("admin", "pass", "ADM-1"));
        daos.getUserDAO().save("staff", new PortStaff("staff", "pass", "PS-1", chq));

        var fleetPanel = onEdt(FleetAdministrationPanel::new);
        var fleetController = new FleetAdministrationController(fleetPanel,
                new FleetAdministrationService(daos, new TripInventoryService(daos.getTripDAO()), () -> "admin"));
        onEdt(() -> {
            fleetController.open();
            fleetController.close();
        });
        waitForEdt();
        assertTrue(onEdt(() -> find(fleetPanel, "fleetSaveShip", JButton.class).isEnabled()));

        var portPanel = onEdt(PortOperationsPanel::new);
        var portController = new PortOperationsController(portPanel,
                new PortOperationsService(daos, () -> "staff", new SystemConfig(5, 3, 30)));
        onEdt(portController::open);
        assertEquals("Λιμάνι αρμοδιότητας: CHQ",
                onEdt(() -> find(portPanel, "portAssignedBanner", javax.swing.JLabel.class).getText()));
        onEdt(() -> {
            find(portPanel, "portTrip", JTextField.class).setText("UNKNOWN");
            find(portPanel, "portDepart", JButton.class).doClick();
            portController.close();
        });
        waitForEdt();
        assertTrue(onEdt(() -> find(portPanel, "portDepart", JButton.class).isEnabled()));
    }

    @Test
    void simulationControllerKeepsStartedStateOnStepFailureAndResetsCleanly() throws Exception {
        var daos = new InMemoryDAOFactory();
        var inventory = new TripInventoryService(daos.getTripDAO());
        var pricing = new TariffPricingService(daos.getTripDAO());
        var notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of());
        var bookings = new gr.tuc.tuclines.service.BookingLifecycleService(daos, inventory, pricing,
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy());
        var weatherService = new WeatherDisruptionService(daos.getTripDAO(), new StandardWeatherPolicy(Set.of()),
                notifier, bookings, new SystemConfig(5, 3, 30));
        var agencies = new AgencyRequestService(daos, inventory, pricing, new StandardRefundPolicy(),
                new ArrivalOrderPolicy());
        var scenarios = new FakeScenarioService(List.of(new ScenarioInfo("S1", "Βασικό σενάριο")));
        WeatherService failingWeather = (from, to) -> List.of();
        var failingAgencies = (gr.tuc.tuclines.interfaces.AgencyGateway) java.lang.reflect.Proxy.newProxyInstance(
                gr.tuc.tuclines.interfaces.AgencyGateway.class.getClassLoader(),
                new Class<?>[] {gr.tuc.tuclines.interfaces.AgencyGateway.class},
                (proxy, method, args) -> {
                    if ("fetchRequests".equals(method.getName())) {
                        throw new IllegalStateException("Απώλεια σύνδεσης");
                    }
                    return null;
                });
        var runner = new SimulationRunner(scenarios, failingWeather, weatherService, bookings,
                daos.getTripDAO(), new SystemConfig(5, 3, 30), failingAgencies, agencies);
        var panel = onEdt(() -> new SimulationPanel(LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 9)));
        var controller = new SimulationController(panel, runner, LocalDate.of(2027, 7, 5),
                LocalDate.of(2027, 7, 9), () -> true);
        onEdt(controller::open);
        waitUntil(() -> onEdt(() -> find(panel, "simulationStart", JButton.class).isEnabled()));
        onEdt(() -> {
            find(panel, "simulationFrom", JTextField.class).setText("2027-07-05T10:00");
            find(panel, "simulationTo", JTextField.class).setText("2027-07-05T12:00");
            find(panel, "simulationStart", JButton.class).doClick();
        });
        waitUntil(() -> onEdt(() -> find(panel, "simulationEvents", JTextArea.class).getText()
                .contains("Σφάλμα προσομοίωσης")));

        onEdt(() -> find(panel, "simulationReset", JButton.class).doClick());
        waitUntil(() -> "2027-07-05T00:00".equals(onEdt(() -> find(panel, "simulationFrom", JTextField.class).getText())));
        onEdt(controller::close);
    }

    @Test
    void bookingControllerHandlesResumeFailureAndTripSearchPreservesCriteria() throws Exception {
        var bookingPanel = onEdt(BookingPanel::new);
        BookingService failingResume = (BookingService) java.lang.reflect.Proxy.newProxyInstance(
                BookingService.class.getClassLoader(), new Class<?>[] {BookingService.class},
                (proxy, method, args) -> {
                    if ("resumePending".equals(method.getName())) {
                        throw new BookingException("Η δέσμευση έληξε.", Reason.HOLD_EXPIRED);
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        var controller = BookingController.withCustomerSupplier(bookingPanel, failingResume, null,
                t -> "T101", () -> "cust");
        var failureMsg = new AtomicReference<String>();
        var latch = new CountDownLatch(1);
        onEdt(() -> controller.resume("BK1",
                t -> new TripSearchPanel.Selection(t, "CHQ", "PIR", LocalDate.of(2027, 7, 6)),
                msg -> {
                    failureMsg.set(msg);
                    latch.countDown();
                }));
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertEquals("Η δέσμευση έληξε.", failureMsg.get());

        var searchPanel = onEdt(() -> new TripSearchPanel(List.of("Χανιά (CHQ)", "Πειραιάς (PIR)"),
                LocalDate.of(2027, 7, 5)));
        var selected = new AtomicReference<TripSearchPanel.Selection>();
        onEdt(() -> {
            searchPanel.onBooking(selected::set);
            searchPanel.setCriteria("Πειραιάς (PIR)", "Χανιά (CHQ)", LocalDate.of(2027, 7, 6));
            searchPanel.showResults(List.of(new Availability("T102",
                    Map.of(SeatCategory.DECK, 10), Map.of(VehicleCategory.CAR, 5), true)), LocalDate.of(2027, 7, 6));
            var table = find(searchPanel, "tripResults", javax.swing.JTable.class);
            table.setRowSelectionInterval(0, 0);
            find(searchPanel, "bookSelectedTrip", JButton.class).doClick();
        });
        assertEquals("Πειραιάς (PIR)", selected.get().origin());
        assertEquals("Χανιά (CHQ)", selected.get().destination());

        var myBookingsPanel = onEdt(MyBookingsPanel::new);
        var queried = new AtomicBoolean();
        var myBookings = new MyBookingsController(myBookingsPanel, new BookingQueryService() {
            @Override
            public List<Booking> myBookings() {
                queried.set(true);
                return List.of();
            }

            @Override
            public List<Ticket> myTickets(String bookingCode) {
                return List.of();
            }
        }, failingResume);
        onEdt(myBookings::close);
        assertFalse(queried.get());

        // Εμφάνιση και έλεγχος συναλλαγής (reconcile) μετά από PAYMENT_UNRESOLVED
        var reconciled = new AtomicBoolean();
        BookingService unresolvedService = (BookingService) java.lang.reflect.Proxy.newProxyInstance(
                BookingService.class.getClassLoader(), new Class<?>[] {BookingService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createBooking" -> new gr.tuc.tuclines.interfaces.PendingBooking("BK9", "cust",
                            new gr.tuc.tuclines.interfaces.Hold("H9", "T101", LocalDateTime.now(),
                                    LocalDateTime.now().plusMinutes(5)),
                            new gr.tuc.tuclines.interfaces.PriceQuote(BigDecimal.TEN, BigDecimal.TEN,
                                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                                    List.of(), List.of(), LocalDateTime.now().plusMinutes(5)));
                    case "confirmBooking" -> throw new BookingException("Άγνωστη", Reason.PAYMENT_UNRESOLVED);
                    case "reconcileBookingPayment" -> {
                        reconciled.set(true);
                        yield java.util.Optional.empty();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var reconcilePanel = onEdt(BookingPanel::new);
        var reconcileController = BookingController.withCustomerSupplier(reconcilePanel, unresolvedService, null,
                t -> "T101", () -> "cust");
        reconcilePanel.onReconcile(reconcileController::reconcile);
        onEdt(() -> reconcileController.open(new TripSearchPanel.Selection("T101", "CHQ", "PIR",
                LocalDate.of(2027, 7, 6))));
        onEdt(() -> reconcileController.reserve(List.of(new gr.tuc.tuclines.interfaces.PassengerRequest(
                "Μαρία Παππά", LocalDate.of(1990, 1, 1),
                gr.tuc.tuclines.model.booking.PassengerCategory.ADULT, SeatCategory.DECK, null, null, "ID1")),
                List.of()));
        waitUntil(() -> onEdt(() -> find(reconcilePanel, "confirmBooking", JButton.class).isEnabled()));
        onEdt(() -> reconcileController.confirm(gr.tuc.tuclines.model.users.PaymentMethodType.CARD));
        waitUntil(() -> onEdt(() -> find(reconcilePanel, "reconcilePayment", JButton.class).isVisible()));
        onEdt(() -> find(reconcilePanel, "reconcilePayment", JButton.class).doClick());
        waitUntil(() -> reconciled.get()
                && onEdt(() -> find(reconcilePanel, "confirmBooking", JButton.class).isEnabled()));
    }

    @Test
    void bookingControllerShowsReconcileWhenResumingUnresolvedBooking() throws Exception {
        var panel = onEdt(BookingPanel::new);
        var reconciled = new java.util.concurrent.atomic.AtomicBoolean(false);
        BookingService unresolvedResume = (BookingService) java.lang.reflect.Proxy.newProxyInstance(
                BookingService.class.getClassLoader(), new Class<?>[] {BookingService.class},
                (proxy, method, args) -> {
                    if ("resumePending".equals(method.getName())) {
                        if (!reconciled.get()) {
                            throw new BookingException("Εκκρεμής συναλλαγή", Reason.PAYMENT_UNRESOLVED);
                        }
                        return new gr.tuc.tuclines.interfaces.PendingBooking("BK-UNR", "cust",
                                new gr.tuc.tuclines.interfaces.Hold("H-UNR", "T101", LocalDateTime.now(),
                                        LocalDateTime.now().plusMinutes(5)),
                                new gr.tuc.tuclines.interfaces.PriceQuote(BigDecimal.TEN, BigDecimal.TEN,
                                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                                        List.of(), List.of(), LocalDateTime.now().plusMinutes(5)));
                    }
                    if ("reconcileBookingPayment".equals(method.getName())) {
                        reconciled.set(true);
                        return java.util.Optional.empty();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        var controller = BookingController.withCustomerSupplier(panel, unresolvedResume, null,
                t -> "T101", () -> "cust");
        panel.onReconcile(controller::reconcile);
        var failureCalled = new java.util.concurrent.atomic.AtomicBoolean(false);
        onEdt(() -> controller.resume("BK-UNR",
                t -> new TripSearchPanel.Selection(t, "CHQ", "PIR", LocalDate.of(2027, 7, 6)),
                msg -> failureCalled.set(true)));
        waitUntil(() -> onEdt(() -> find(panel, "reconcilePayment", JButton.class).isVisible()
                && !find(panel, "confirmBooking", JButton.class).isEnabled()
                && find(panel, "reconcilePayment", JButton.class).getParent().isVisible()));
        assertFalse(failureCalled.get());
        onEdt(() -> find(panel, "reconcilePayment", JButton.class).doClick());
        waitUntil(() -> reconciled.get()
                && onEdt(() -> find(panel, "confirmBooking", JButton.class).isEnabled()));
    }

    @Test
    void adminReportsFormatGreekValuesTripUpdateDisablesBookAndUnresolvedAllowsBack() throws Exception {
        var adminPanel = onEdt(gr.tuc.tuclines.view.AdminOperationsPanel::new);
        var bundle = new gr.tuc.tuclines.service.ReportingService.ReportBundle(
                List.of(new gr.tuc.tuclines.service.ReportingService.TripReportRow(
                        "T101", "R1", "2027-07-05T21:00", "SCHEDULED", 10, 100, 10.0, new BigDecimal("120.50"))),
                List.of(), List.of(),
                List.of(new gr.tuc.tuclines.service.ReportingService.LedgerRow(
                        "TX1", LocalDateTime.of(2027, 7, 5, 10, 15), "T101", "BK1", "PelagosPay",
                        gr.tuc.tuclines.model.booking.TransactionType.CHARGE, new BigDecimal("42.50"),
                        gr.tuc.tuclines.model.booking.TransactionStatus.SUCCEEDED, "Πληρωμή")),
                List.of(), List.of(),
                List.of(new gr.tuc.tuclines.service.ReportingService.SalesRow(
                        "WEB", "DECK", 2, new BigDecimal("70.00"))),
                List.of());
        var call = new gr.tuc.tuclines.model.operations.PendingServiceCall(
                "C1", gr.tuc.tuclines.model.operations.ExternalService.AGENCY_SERVICE,
                "POST_RESULTS", "{}", 1, LocalDateTime.of(2027, 7, 5, 11, 0),
                gr.tuc.tuclines.model.operations.ServiceCallStatus.PENDING);
        onEdt(() -> adminPanel.showData(bundle, List.of(call)));
        onEdt(() -> {
            var trips = find(adminPanel, "reportTripsTable", JTable.class);
            assertEquals("05/07/2027 21:00", trips.getValueAt(0, 2));
            assertEquals("Προγραμματισμένο", trips.getValueAt(0, 3));
            var calls = find(adminPanel, "pendingCallsTable", JTable.class);
            assertEquals("Υπηρεσία πρακτορείων", calls.getValueAt(0, 1));
            assertEquals("Εκκρεμής", calls.getValueAt(0, 6));
        });

        var searchPanel = onEdt(() -> new TripSearchPanel(List.of("CHQ", "PIR"), LocalDate.of(2027, 7, 5)));
        var avail = new gr.tuc.tuclines.interfaces.Availability("T101",
                java.util.Map.of(gr.tuc.tuclines.model.network.SeatCategory.DECK, 50),
                java.util.Map.of(), true);
        onEdt(() -> {
            searchPanel.showResults(List.of(avail), LocalDate.of(2027, 7, 5));
            find(searchPanel, "tripResults", JTable.class).setRowSelectionInterval(0, 0);
            assertTrue(find(searchPanel, "bookSelectedTrip", JButton.class).isEnabled());
            searchPanel.showTripUpdate();
            assertFalse(find(searchPanel, "bookSelectedTrip", JButton.class).isEnabled());
        });

        var bookingPanel = onEdt(BookingPanel::new);
        BookingService unresolvedConfirm = (BookingService) java.lang.reflect.Proxy.newProxyInstance(
                BookingService.class.getClassLoader(), new Class<?>[] {BookingService.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "createBooking" -> new gr.tuc.tuclines.interfaces.PendingBooking("BK-U", "cust",
                            new gr.tuc.tuclines.interfaces.Hold("H-U", "T101", LocalDateTime.now(),
                                    LocalDateTime.now().plusMinutes(5)),
                            new gr.tuc.tuclines.interfaces.PriceQuote(BigDecimal.TEN, BigDecimal.TEN,
                                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                                    List.of(), List.of(), LocalDateTime.now().plusMinutes(5)));
                    case "confirmBooking" -> throw new BookingException("Ανεπιβεβαίωτη", Reason.PAYMENT_UNRESOLVED);
                    case "cancelBooking" -> throw new BookingException("Ανεπιβεβαίωτη", Reason.PAYMENT_UNRESOLVED);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var bc = BookingController.withCustomerSupplier(bookingPanel, unresolvedConfirm, null, t -> "T101", () -> "cust");
        bookingPanel.onPay(bc::confirm);
        onEdt(() -> bc.open(new TripSearchPanel.Selection("T101", "CHQ", "PIR", LocalDate.of(2027, 7, 5))));
        onEdt(() -> {
            var pax = find(bookingPanel, "bookingPassengers", JTable.class);
            pax.setValueAt("Νίκος", 0, 0);
            pax.setValueAt("10/05/1990", 0, 1);
            pax.setValueAt("ΑΔΤ1", 0, 4);
        });
        onEdt(() -> bc.reserve(List.of(new gr.tuc.tuclines.interfaces.PassengerRequest("Νίκος",
                LocalDate.of(1990, 5, 10), gr.tuc.tuclines.model.booking.PassengerCategory.ADULT,
                gr.tuc.tuclines.model.network.SeatCategory.DECK, null, null)), List.of(), null));
        waitUntil(() -> onEdt(() -> find(bookingPanel, "confirmBooking", JButton.class).isEnabled()));
        onEdt(() -> find(bookingPanel, "confirmBooking", JButton.class).doClick());
        waitUntil(() -> onEdt(() -> find(bookingPanel, "reconcilePayment", JButton.class).isVisible()));
        var left = new java.util.concurrent.atomic.AtomicBoolean(false);
        onEdt(() -> bc.back(sel -> left.set(true)));
        waitUntil(left::get);
        assertTrue(left.get());
    }

    private static <T> T onEdt(java.util.concurrent.Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) {
            return action.call();
        }
        var result = new AtomicReference<T>();
        var error = new AtomicReference<Throwable>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                result.set(action.call());
            } catch (Throwable failure) {
                error.set(failure);
            }
        });
        if (error.get() != null) {
            throw new AssertionError(error.get());
        }
        return result.get();
    }

    private static void onEdt(Runnable action) throws Exception {
        onEdt(() -> {
            action.run();
            return null;
        });
    }

    private static void waitForEdt() throws Exception {
        for (int i = 0; i < 4; i++) {
            Thread.sleep(25);
            SwingUtilities.invokeAndWait(() -> { });
        }
    }

    private static void waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            SwingUtilities.invokeAndWait(() -> { });
            if (Boolean.TRUE.equals(condition.call())) {
                return;
            }
            Thread.sleep(20);
        }
        assertTrue(Boolean.TRUE.equals(condition.call()));
    }

    private static <T extends java.awt.Component> T find(java.awt.Container root, String name, Class<T> type) {
        T found = findOrNull(root, name, type);
        if (found == null) {
            throw new AssertionError("Missing component: " + name);
        }
        return found;
    }

    private static <T extends java.awt.Component> T findOrNull(java.awt.Container root, String name, Class<T> type) {
        if (name.equals(root.getName()) && type.isInstance(root)) {
            return type.cast(root);
        }
        for (var child : root.getComponents()) {
            if (name.equals(child.getName()) && type.isInstance(child)) {
                return type.cast(child);
            }
            if (child instanceof java.awt.Container container) {
                T found = findOrNull(container, name, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
