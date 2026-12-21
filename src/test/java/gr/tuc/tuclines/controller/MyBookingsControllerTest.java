package gr.tuc.tuclines.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JRadioButton;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.BookingSummary;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.PriceDifference;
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
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.BookingQueryServiceImpl;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.service.TripInventoryService;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.simulation.SystemClock;
import gr.tuc.tuclines.view.MyBookingsPanel;

class MyBookingsControllerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2027, 7, 1, 10, 0);
    private static final LocalDateTime DEPARTURE = LocalDateTime.of(2027, 7, 10, 21, 0);

    private InMemoryDAOFactory daos;
    private BookingQueryServiceImpl queries;
    private BookingLifecycleService lifecycle;
    private String activeCustomer = "maria";

    @BeforeEach
    void setUp() throws BookingException {
        SystemClock.getInstance().setTime(NOW);
        daos = new InMemoryDAOFactory();
        var chania = new Port("CHQ", "Σούδα", "Χανιά", new BigDecimal("2.00"));
        var piraeus = new Port("PIR", "Πειραιάς", "Πειραιάς", new BigDecimal("2.00"));
        var ship = new Ship("S1", "Κύδων", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 10));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, 10));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 5));

        var route = new Route("R1", LocalTime.of(21, 0), Duration.ofHours(9), "MON,FRI",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, chania, piraeus, ship);
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH,
                new BigDecimal("40.00"), null));
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "NUMBERED_SEAT", Season.HIGH,
                new BigDecimal("50.00"), null));
        route.addRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, "CAR", Season.HIGH,
                new BigDecimal("60.00"), null));
        daos.getRouteDAO().save("R1", route);

        Trip trip = route.scheduleTrip("T1", DEPARTURE, DEPARTURE.plusHours(9), ship);
        daos.getTripDAO().save("T1", trip);

        daos.getUserDAO().save("maria", new Customer("maria", "pw", "Μαρία Παππά",
                "maria@test.gr", "6900", "Κάρτα •••• 1234", ChannelType.EMAIL));
        daos.getUserDAO().save("empty", new Customer("empty", "pw", "Κενός",
                "empty@test.gr", "6901", "Κάρτα •••• 1234", ChannelType.EMAIL));

        lifecycle = new BookingLifecycleService(daos, new TripInventoryService(daos.getTripDAO()),
                new TariffPricingService(daos.getTripDAO()),
                new StubPaymentService(SystemClock.getInstance().asClock()), new StandardRefundPolicy());
        queries = new BookingQueryServiceImpl(() -> activeCustomer, daos.getUserDAO(), daos.getBookingDAO());

        PendingBooking pending = lifecycle.createBooking(new BookingRequest("T1", "R1", DEPARTURE.toLocalDate(),
                "maria",
                List.of(
                        new PassengerRequest("Μαρία Παππά", LocalDate.of(1990, 1, 1),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null),
                        new PassengerRequest("Ελένη Παππά", LocalDate.of(1992, 1, 1),
                                PassengerCategory.ADULT, SeatCategory.DECK, null, null)),
                List.of(new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1234", 0)),
                null));
        lifecycle.confirmBooking(pending.bookingCode(), new PaymentRequest(
                pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
    }

    @AfterEach
    void tearDown() {
        SystemClock.getInstance().useRealTime();
    }

    private MyBookingsPanel buildView(BookingService service) throws Exception {
        return edt(() -> {
            var panel = new MyBookingsPanel();
            var controller = new MyBookingsController(panel, queries, service);
            panel.onRefresh(controller::refresh);
            panel.onOpenBooking(controller::openBooking);
            panel.onQuoteCategoryChange(controller::quoteCategoryChange);
            panel.onConfirmCategoryChange(controller::confirmCategoryChange);
            panel.onConfirmRename(controller::confirmRename);
            panel.onConfirmCancellation(controller::confirmCancellation);
            controller.open();
            return panel;
        });
    }

    @Test
    void listsBookingsAndShowsEmptyStateForCustomerWithoutBookings() throws Exception {
        MyBookingsPanel panel = buildView(lifecycle);
        var table = (JTable) named(panel, "myBookingsTable");
        assertTrue(waitFor(() -> table.getRowCount() == 1));
        assertEquals("BK1", edt(() -> table.getValueAt(0, 0)));

        activeCustomer = "empty";
        click(panel, "refreshBookings");
        assertTrue(waitFor(() -> table.getRowCount() == 0));
        assertTrue(edt(() -> ((JLabel) named(panel, "myBookingsStatus")).getText().contains("Δεν βρέθηκαν")));
    }

    @Test
    void categoryChangeQuotesAndUpdatesTicketPriceAndCategory() throws Exception {
        MyBookingsPanel panel = buildView(lifecycle);
        var bookingsTable = (JTable) named(panel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 1));
        click(panel, "viewBookingDetails");

        var ticketsTable = (JTable) named(panel, "bookingTicketsTable");
        assertTrue(waitFor(() -> ticketsTable.getRowCount() == 3));

        click(panel, "openChangeCategory");
        edt(() -> {
            ((JComboBox<?>) named(panel, "newSeatCategory")).setSelectedItem(SeatCategory.NUMBERED_SEAT);
            return null;
        });
        click(panel, "quoteCategoryChange");
        assertTrue(waitFor(() -> ((JButton) named(panel, "confirmCategoryChange")).isEnabled()));
        assertTrue(edt(() -> ((JLabel) named(panel, "categoryQuoteSummary")).getText().contains("10,00")));

        click(panel, "confirmCategoryChange");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "myBookingsStatus")).getText()
                .contains("ενημερώθηκε")));
        assertEquals("Αριθμημένη θέση",
                edt(() -> daos.getBookingDAO().findById("BK1").orElseThrow().getTickets().get(0))
                        instanceof gr.tuc.tuclines.model.booking.PassengerTicket pt
                        ? gr.tuc.tuclines.view.UiTheme.seatCategoryLabel(pt.getSeatCategory()) : "");
    }

    @Test
    void priceChangedRequiresFreshConfirmationBeforeApplyingChange() throws Exception {
        boolean[] throwChangedOnce = {true};
        BookingService priceChangingService = new BookingService() {
            @Override
            public PendingBooking createBooking(BookingRequest request) throws BookingException {
                return lifecycle.createBooking(request);
            }

            @Override
            public BookingConfirmation confirmBooking(String bookingCode, PaymentRequest payment)
                    throws BookingException {
                return lifecycle.confirmBooking(bookingCode, payment);
            }

            @Override
            public CancellationQuote cancelBooking(String bookingCode, List<String> ticketNumbers)
                    throws BookingException {
                return lifecycle.cancelBooking(bookingCode, ticketNumbers);
            }

            @Override
            public BookingSummary renamePassenger(String bookingCode, String ticketNumber, String newFullName)
                    throws BookingException {
                return lifecycle.renamePassenger(bookingCode, ticketNumber, newFullName);
            }

            @Override
            public PriceDifference quoteCategoryChange(String bookingCode, String ticketNumber,
                    SeatCategory newCategory) throws BookingException {
                if (throwChangedOnce[0]) {
                    return new PriceDifference(bookingCode, ticketNumber, newCategory, new BigDecimal("5.00"));
                }
                return lifecycle.quoteCategoryChange(bookingCode, ticketNumber, newCategory);
            }

            @Override
            public BookingSummary changeCategory(PriceDifference acceptedQuote) throws BookingException {
                if (throwChangedOnce[0]) {
                    throwChangedOnce[0] = false;
                    throw new BookingException("changed", BookingException.Reason.PRICE_CHANGED);
                }
                return lifecycle.changeCategory(acceptedQuote);
            }

            @Override
            public void reconcilePayment(String bookingCode) throws BookingException {
                lifecycle.reconcilePayment(bookingCode);
            }
        };

        MyBookingsPanel panel = buildView(priceChangingService);
        var bookingsTable = (JTable) named(panel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 1));
        click(panel, "viewBookingDetails");
        var ticketsTable = (JTable) named(panel, "bookingTicketsTable");
        assertTrue(waitFor(() -> ticketsTable.getRowCount() == 3));

        click(panel, "openChangeCategory");
        edt(() -> {
            ((JComboBox<?>) named(panel, "newSeatCategory")).setSelectedItem(SeatCategory.NUMBERED_SEAT);
            return null;
        });
        click(panel, "quoteCategoryChange");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "categoryQuoteSummary")).getText().contains("5,00")));

        click(panel, "confirmCategoryChange");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "categoryQuoteSummary")).getText().contains("10,00")));
        assertTrue(edt(() -> ((JLabel) named(panel, "myBookingsStatus")).getText().contains("άλλαξε")));

        click(panel, "confirmCategoryChange");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "myBookingsStatus")).getText()
                .contains("ενημερώθηκε")));
    }

    @Test
    void renamePassengerRejectsLargeEditAndAppliesTypoFix() throws Exception {
        MyBookingsPanel panel = buildView(lifecycle);
        var bookingsTable = (JTable) named(panel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 1));
        click(panel, "viewBookingDetails");
        var ticketsTable = (JTable) named(panel, "bookingTicketsTable");
        assertTrue(waitFor(() -> ticketsTable.getRowCount() == 3));

        click(panel, "openRenamePassenger");
        edt(() -> {
            ((JTextField) named(panel, "newPassengerName")).setText("Εντελώς Άλλο");
            return null;
        });
        click(panel, "confirmRename");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "myBookingsStatus")).getText().contains("2 χαρακτήρες")));

        edt(() -> {
            ((JTextField) named(panel, "newPassengerName")).setText("Μαρία Παπά");
            return null;
        });
        click(panel, "confirmRename");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "myBookingsStatus")).getText()
                .contains("διορθώθηκε")));
    }

    @Test
    void partialAndFullCancellationShowRefundOrDriverValidation() throws Exception {
        MyBookingsPanel panel = buildView(lifecycle);
        var bookingsTable = (JTable) named(panel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 1));
        click(panel, "viewBookingDetails");
        var ticketsTable = (JTable) named(panel, "bookingTicketsTable");
        assertTrue(waitFor(() -> ticketsTable.getRowCount() == 3));

        click(panel, "openCancelBooking");
        edt(() -> {
            ((JRadioButton) named(panel, "cancelSelectedTickets")).doClick(0);
            var cancelTable = (JTable) named(panel, "cancelTicketsTable");
            cancelTable.setValueAt(Boolean.TRUE, 0, 0); // οδηγός χωρίς το όχημα
            return null;
        });
        click(panel, "confirmCancellation");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "myBookingsStatus")).getText().contains("όχημα")));

        edt(() -> {
            var cancelTable = (JTable) named(panel, "cancelTicketsTable");
            cancelTable.setValueAt(Boolean.FALSE, 0, 0);
            cancelTable.setValueAt(Boolean.TRUE, 1, 0); // Ελένη Παππά
            return null;
        });
        click(panel, "confirmCancellation");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "cancelBookingHeader")).getText().contains("Επιστροφή")));
        assertEquals(gr.tuc.tuclines.model.booking.TicketStatus.ACTIVE,
                daos.getBookingDAO().findById("BK1").orElseThrow().getTickets().get(1).getStatus());
        click(panel, "confirmCancellation");
        assertTrue(waitFor(() -> ((JLabel) named(panel, "cancellationResultSummary")).getText()
                .contains("Ποσό επιστροφής")));

        click(panel, "finishCancellation");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 1));
        assertFalse(daos.getBookingDAO().findById("BK1").orElseThrow().getStatus() == BookingStatus.CANCELLED);
    }

    @Test
    void bookingCreatedThroughBookingControllerAppearsInMyBookingsAndUpdatesInventory() throws Exception {
        var demo = gr.tuc.tuclines.DemoBookingsFixture.create();
        var searchPanel = edt(() -> new gr.tuc.tuclines.view.TripSearchPanel(
                demo.portNames, demo.defaultSearchDate, demo.scheduledDates));
        var searchController = new TripSearchController(searchPanel, demo.tripSearchService,
                demo.inventoryService, new gr.tuc.tuclines.model.network.TripStatusEvents());
        edt(() -> {
            searchPanel.onSearch(searchController::search);
            searchController.open();
            return null;
        });

        click(searchPanel, "searchTrips");
        var resultsTable = (JTable) named(searchPanel, "tripResults");
        assertTrue(waitFor(() -> resultsTable.getRowCount() >= 1));

        String tripCode = edt(() -> (String) resultsTable.getValueAt(0, 0));
        int deckBefore = edt(() -> (Integer) resultsTable.getValueAt(0, 2));

        var bookingPanel = edt(gr.tuc.tuclines.view.BookingPanel::new);
        var bookingController = new BookingController(bookingPanel, demo.bookingService, demo.inventoryService,
                demo.routeCodeLookup, gr.tuc.tuclines.DemoBookingsFixture.CUSTOMER_ID);
        edt(() -> {
            bookingPanel.onReserve(bookingController::reserve);
            bookingPanel.onPay(bookingController::confirm);
            bookingController.open(new gr.tuc.tuclines.view.TripSearchPanel.Selection(
                    tripCode, "Χανιά", "Πειραιάς", demo.defaultSearchDate));
            var table = (JTable) named(bookingPanel, "bookingPassengers");
            table.setValueAt("Γιώργος Νικολάου", 0, 0);
            table.setValueAt("15/03/1992", 0, 1);
            table.setValueAt("AZ123456", 0, 4);
            return null;
        });

        click(bookingPanel, "reserveBooking");
        assertTrue(waitFor(() -> ((JButton) named(bookingPanel, "confirmBooking")).isEnabled()));
        click(bookingPanel, "confirmBooking");
        assertTrue(waitFor(() -> !((javax.swing.JTextArea) named(bookingPanel, "issuedTickets")).getText().isBlank()));

        var myBookingsPanel = edt(gr.tuc.tuclines.view.MyBookingsPanel::new);
        var myBookingsController = new MyBookingsController(myBookingsPanel, demo.queryService, demo.bookingService);
        edt(() -> {
            myBookingsPanel.onRefresh(myBookingsController::refresh);
            myBookingsController.open();
            return null;
        });

        var bookingsTable = (JTable) named(myBookingsPanel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 3));

        int deckAfter = demo.inventoryService.availability(tripCode).seats(SeatCategory.DECK);
        assertEquals(deckBefore - 1, deckAfter);
        myBookingsController.close();
        searchController.close();
    }

    @Test
    void abandoningPendingBookingReleasesHoldAndRemovesPendingBooking() throws Exception {
        var demo = gr.tuc.tuclines.DemoBookingsFixture.create();
        String tripCode = demo.tripSearchService.findTripCodes("Χανιά", "Πειραιάς", demo.defaultSearchDate).get(0);
        int deckBefore = demo.inventoryService.availability(tripCode).seats(SeatCategory.DECK);

        var bookingPanel = edt(gr.tuc.tuclines.view.BookingPanel::new);
        var bookingController = new BookingController(bookingPanel, demo.bookingService,
                demo::abandonPendingBooking, demo.routeCodeLookup,
                gr.tuc.tuclines.DemoBookingsFixture.CUSTOMER_ID);
        edt(() -> {
            bookingController.open(new gr.tuc.tuclines.view.TripSearchPanel.Selection(
                    tripCode, "Χανιά", "Πειραιάς", demo.defaultSearchDate));
            bookingController.reserve(
                    List.of(new PassengerRequest("Γιώργος Νικολάου", LocalDate.of(1992, 3, 15),
                            PassengerCategory.ADULT, SeatCategory.DECK, null, null)),
                    List.of());
            return null;
        });

        assertTrue(waitFor(() -> ((JButton) named(bookingPanel, "confirmBooking")).isEnabled()));
        assertEquals(deckBefore - 1, demo.inventoryService.availability(tripCode).seats(SeatCategory.DECK));

        boolean[] returned = {false};
        edt(() -> {
            bookingController.back(selection -> returned[0] = true);
            return null;
        });

        assertTrue(waitFor(() -> returned[0]));
        assertEquals(deckBefore, demo.inventoryService.availability(tripCode).seats(SeatCategory.DECK));

        var myBookingsPanel = edt(gr.tuc.tuclines.view.MyBookingsPanel::new);
        var myBookingsController = new MyBookingsController(myBookingsPanel, demo.queryService, demo.bookingService);
        edt(() -> {
            myBookingsController.open();
            return null;
        });
        var bookingsTable = (JTable) named(myBookingsPanel, "myBookingsTable");
        assertTrue(waitFor(() -> bookingsTable.getRowCount() == 2));
        myBookingsController.close();
    }

    @Test
    void birthDatePickerCellEditorCommitsSelectedCalendarDate() throws Exception {
        var bookingPanel = edt(gr.tuc.tuclines.view.BookingPanel::new);
        edt(() -> {
            bookingPanel.open(new gr.tuc.tuclines.view.TripSearchPanel.Selection(
                    "TL101", "Χανιά", "Πειραιάς", LocalDate.of(2026, 12, 23)));
            var table = (JTable) named(bookingPanel, "bookingPassengers");
            table.editCellAt(0, 1);
            var editor = (gr.tuc.tuclines.view.DatePickerField) table.getEditorComponent();
            var popupMethod = gr.tuc.tuclines.view.DatePickerField.class.getDeclaredMethod("popup");
            popupMethod.setAccessible(true);
            var popup = (javax.swing.JPopupMenu) popupMethod.invoke(editor);
            ((JComboBox<?>) named(popup, "calendarYear")).setSelectedItem(1998);
            ((JComboBox<?>) named(popup, "calendarMonth")).setSelectedIndex(6);
            ((JButton) named(popup, "calDay-22")).doClick(0);
            return null;
        });

        var table = (JTable) named(bookingPanel, "bookingPassengers");
        assertTrue(waitFor(() -> !table.isEditing() && "22/07/1998".equals(table.getValueAt(0, 1))));
    }

    private static <T> T edt(Callable<T> task) throws Exception {
        var future = new FutureTask<>(task);
        SwingUtilities.invokeAndWait(future);
        return future.get();
    }

    private static void click(Container root, String name) throws Exception {
        edt(() -> {
            ((JButton) named(root, name)).doClick(0);
            return null;
        });
    }

    private static boolean waitFor(Callable<Boolean> condition) throws Exception {
        for (int i = 0; i < 200; i++) {
            if (edt(condition)) {
                return true;
            }
            Thread.sleep(20);
        }
        return false;
    }

    private static Component named(Container parent, String name) {
        for (Component component : parent.getComponents()) {
            if (Objects.equals(component.getName(), name)) {
                return component;
            }
            if (component instanceof Container child) {
                Component found = named(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
