package gr.tuc.tuclines;

import javax.swing.SwingUtilities;

import gr.tuc.tuclines.controller.AuthController;
import gr.tuc.tuclines.controller.BookingController;
import gr.tuc.tuclines.controller.MyBookingsController;
import gr.tuc.tuclines.controller.NotificationsController;
import gr.tuc.tuclines.controller.ProfileController;
import gr.tuc.tuclines.controller.TripSearchController;
import gr.tuc.tuclines.interfaces.AccountService.Role;
import gr.tuc.tuclines.model.network.TripStatusEvents;
import gr.tuc.tuclines.view.AuthPanel;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.MainWindow;
import gr.tuc.tuclines.view.MyBookingsPanel;
import gr.tuc.tuclines.view.NotificationsPanel;
import gr.tuc.tuclines.view.ProfilePanel;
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
            demo.setCurrentUser(null);

            var searchPanel = new TripSearchPanel(demo.portNames, demo.defaultSearchDate, demo.scheduledDates);
            var search = new TripSearchController(searchPanel, demo.tripSearchService,
                    demo.inventoryService, new TripStatusEvents());
            searchPanel.onSearch(search::search);

            var bookingPanel = new BookingPanel();
            var booking = BookingController.withCustomerSupplier(bookingPanel, demo.bookingService,
                    demo::abandonPendingBooking, demo.routeCodeLookup, demo::getCurrentUser);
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

            var authPanel = new AuthPanel();
            var profilePanel = new ProfilePanel();
            var profile = new ProfileController(profilePanel, demo.accountService);
            profilePanel.onRefresh(profile::refresh);
            profilePanel.onSaveProfile(profile::updateProfile);
            profilePanel.onSavePaymentMethod(profile::savePaymentMethod);
            profilePanel.onRemovePaymentMethod(profile::removePaymentMethod);

            var notificationsPanel = new NotificationsPanel();
            var notifications = new NotificationsController(notificationsPanel, demo.notificationQueryService);
            notificationsPanel.onRefresh(notifications::refresh);

            MainWindow[] holder = new MainWindow[1];
            Role[] currentRole = { null };
            var auth = new AuthController(authPanel, demo.accountService, account -> {
                demo.setCurrentUser(account.username());
                currentRole[0] = account.role();
                holder[0].setSession(account);
                holder[0].showHome();
            });
            authPanel.onLogin(auth::login);
            authPanel.onRegister(auth::register);

            var window = new MainWindow(
                    searchPanel, search::open, search::close,
                    bookingPanel, booking::open,
                    myBookingsPanel, myBookings::open, myBookings::close,
                    authPanel, auth::openLogin, auth::close,
                    profilePanel, profile::open, profile::close,
                    notificationsPanel, notifications::open, notifications::close,
                    () -> {
                        demo.setCurrentUser(null);
                        currentRole[0] = null;
                        profilePanel.clear();
                        notificationsPanel.clear();
                        myBookingsPanel.clear();
                        holder[0].setSession(null);
                        holder[0].showHome();
                    },
                    () -> currentRole[0] == Role.CUSTOMER);
            holder[0] = window;
            window.setSession(null);

            bookingPanel.onBack(() -> booking.back(selection -> {
                window.showSearch();
                search.search(selection.origin(), selection.destination(), selection.departureDate());
            }));
            bookingPanel.onOpenMyBookings(window::showMyBookings);
            window.onLeaveBooking(next -> booking.back(ignored -> next.run()));
            window.onLeaveMyBookings(myBookings::requestLeave);
            window.onLeaveProfile(profile::requestLeave);
            window.onLeaveAuth(auth::requestLeave);
            window.setVisible(true);
        });
    }
}
