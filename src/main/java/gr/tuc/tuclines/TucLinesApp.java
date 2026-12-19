package gr.tuc.tuclines;

import java.time.Clock;
import java.util.List;
import javax.swing.SwingUtilities;

import gr.tuc.tuclines.controller.BookingController;
import gr.tuc.tuclines.controller.MyBookingsController;
import gr.tuc.tuclines.controller.TripSearchController;
import gr.tuc.tuclines.model.network.TripStatusEvents;
import gr.tuc.tuclines.service.stub.StubBookingService;
import gr.tuc.tuclines.service.stub.StubInventoryService;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.service.stub.StubPricingService;
import gr.tuc.tuclines.service.stub.StubTripSearchService;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.MainWindow;
import gr.tuc.tuclines.view.MyBookingsPanel;
import gr.tuc.tuclines.view.TripSearchPanel;
import gr.tuc.tuclines.view.UiTheme;

/** Σημείο εκκίνησης της επιτραπέζιας εφαρμογής TUC Lines. */
public final class TucLinesApp {

    private TucLinesApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiTheme.installLookAndFeel();
            Clock clock = Clock.systemDefaultZone();
            var trips = new StubTripSearchService();
            var inventory = new StubInventoryService(clock);
            var bookings = new StubBookingService(inventory, new StubPricingService(clock),
                    new StubPaymentService(clock), clock);
            var searchPanel = new TripSearchPanel(
                    List.of("Χανιά", "Πειραιάς", "Ηράκλειο", "Σαντορίνη", "Μήλος"),
                    StubTripSearchService.DEMO_DATE);
            var search = new TripSearchController(searchPanel, trips, inventory, new TripStatusEvents());
            searchPanel.onSearch(search::search);

            var bookingPanel = new BookingPanel();
            var booking = new BookingController(bookingPanel, bookings, trips::routeCode, "demo-customer");
            bookingPanel.onReserve(booking::reserve);
            bookingPanel.onPay(booking::confirm);

            var demo = DemoBookingsFixture.create();
            var myBookingsPanel = new MyBookingsPanel();
            var myBookings = new MyBookingsController(myBookingsPanel, demo.queryService, demo.bookingService);
            myBookingsPanel.onRefresh(myBookings::refresh);
            myBookingsPanel.onOpenBooking(myBookings::openBooking);
            myBookingsPanel.onQuoteCategoryChange(myBookings::quoteCategoryChange);
            myBookingsPanel.onConfirmCategoryChange(myBookings::confirmCategoryChange);
            myBookingsPanel.onConfirmRename(myBookings::confirmRename);
            myBookingsPanel.onConfirmCancellation(myBookings::confirmCancellation);

            var window = new MainWindow(searchPanel, search::open, search::close, bookingPanel, booking::open,
                    myBookingsPanel, myBookings::open, myBookings::close);
            bookingPanel.onBack(() -> booking.back(selection -> {
                window.showSearch();
                search.search(selection.origin(), selection.destination(), selection.departureDate());
            }));
            window.setVisible(true);
        });
    }
}
