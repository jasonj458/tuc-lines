package gr.tuc.tuclines;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.controller.BookingController;
import gr.tuc.tuclines.controller.MyBookingsController;
import gr.tuc.tuclines.controller.TripSearchController;
import gr.tuc.tuclines.model.network.TripStatusEvents;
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
            var demo = DemoBookingsFixture.create();

            var searchPanel = new TripSearchPanel(demo.portNames, demo.defaultSearchDate, demo.scheduledDates);
            var search = new TripSearchController(searchPanel, demo.tripSearchService,
                    demo.inventoryService, new TripStatusEvents());
            searchPanel.onSearch(search::search);

            var bookingPanel = new BookingPanel();
            var booking = new BookingController(bookingPanel, demo.bookingService, demo::abandonPendingBooking,
                    demo.routeCodeLookup, DemoBookingsFixture.CUSTOMER_ID);
            bookingPanel.onReserve(booking::reserve);
            bookingPanel.onPay(booking::confirm);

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
            bookingPanel.onOpenMyBookings(window::showMyBookings);
            window.onLeaveBooking(next -> booking.back(ignored -> next.run()));
            window.onLeaveMyBookings(next -> {
                if (!myBookings.isMutating()) {
                    next.run();
                }
            });
            window.setVisible(true);
        });
    }
}
