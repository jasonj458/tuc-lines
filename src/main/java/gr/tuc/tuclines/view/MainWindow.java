package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;

/** Κύριο παράθυρο και πλοήγηση μεταξύ αρχικής, αναζήτησης, κράτησης και κρατήσεων πελάτη. */
public final class MainWindow extends JFrame {
    private static final String HOME = "home";
    private static final String SEARCH = "search";
    private static final String BOOKING = "booking";
    private static final String MY_BOOKINGS = "myBookings";

    private final Shell shell;

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
            BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
            MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings) {
        super("TUC Lines");
        this.shell = new Shell(search, openSearch, closeSearch, booking, openBooking,
                myBookings, openMyBookings, closeMyBookings);
        setName("mainWindow");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                shell.onWindowClosed();
            }
        });

        setContentPane(shell);
        pack();
        setMinimumSize(new Dimension(920, 620));
        setLocationRelativeTo(null);
    }

    public void onLeaveBooking(Consumer<Runnable> guard) {
        shell.onLeaveBooking(guard);
    }

    public void onLeaveMyBookings(Consumer<Runnable> guard) {
        shell.onLeaveMyBookings(guard);
    }

    public void showSearch() {
        shell.showSearch();
    }

    public void showMyBookings() {
        shell.showMyBookings();
    }

    static final class Shell extends JPanel {
        private final CardLayout layout = new CardLayout();
        private final JPanel screens = new JPanel(layout);
        private final Runnable openSearch;
        private final Runnable closeSearch;
        private final Runnable openMyBookings;
        private final Runnable closeMyBookings;
        private final JButton navHome = UiTheme.navButton("Αρχική");
        private final JButton navSearch = UiTheme.navButton("Αναζήτηση δρομολογίων");
        private final JButton navMyBookings = UiTheme.navButton("Οι κρατήσεις μου");
        private String activeScreen = HOME;
        private Consumer<Runnable> leaveBookingGuard = Runnable::run;
        private Consumer<Runnable> leaveMyBookingsGuard = Runnable::run;

        Shell(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
                BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
                MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings) {
            super(new BorderLayout());
            this.openSearch = openSearch;
            this.closeSearch = closeSearch;
            this.openMyBookings = openMyBookings;
            this.closeMyBookings = closeMyBookings;

            var navBar = buildNavBar();

            var searchButton = UiTheme.primaryButton("Αναζήτηση δρομολογίων");
            searchButton.setName("openTripSearch");
            searchButton.addActionListener(event -> navigateTo(this::showSearch));

            var myBookingsButton = UiTheme.secondaryButton("Οι κρατήσεις μου");
            myBookingsButton.setName("openMyBookings");
            myBookingsButton.addActionListener(event -> navigateTo(this::showMyBookings));

            var home = buildHomeScreen(searchButton, myBookingsButton);

            var backButton = UiTheme.secondaryButton("Αρχική");
            backButton.setName("backToHome");
            backButton.addActionListener(event -> navigateTo(() -> showHome(searchButton)));

            var navigation = new JPanel(new BorderLayout());
            navigation.setBackground(UiTheme.BACKGROUND);
            navigation.setBorder(BorderFactory.createEmptyBorder(12, 20, 0, 20));
            navigation.add(backButton, BorderLayout.WEST);

            var searchScreen = new JPanel(new BorderLayout());
            searchScreen.setBackground(UiTheme.BACKGROUND);
            searchScreen.add(navigation, BorderLayout.NORTH);
            searchScreen.add(search, BorderLayout.CENTER);

            search.onBooking(selection -> {
                openBooking.accept(selection);
                closeSearch.run();
                setActiveScreen(BOOKING);
            });
            myBookings.onBackHome(() -> navigateTo(() -> showHome(myBookingsButton)));

            navHome.addActionListener(event -> navigateTo(() -> showHome(searchButton)));
            navSearch.addActionListener(event -> navigateTo(this::showSearch));
            navMyBookings.addActionListener(event -> navigateTo(this::showMyBookings));

            screens.add(home, HOME);
            screens.add(searchScreen, SEARCH);
            screens.add(booking, BOOKING);
            screens.add(myBookings, MY_BOOKINGS);

            setBackground(UiTheme.BACKGROUND);
            add(navBar, BorderLayout.NORTH);
            add(screens, BorderLayout.CENTER);
            setPreferredSize(new Dimension(1040, 680));
            updateNavHighlight();
        }

        void onWindowClosed() {
            if (BOOKING.equals(activeScreen)) {
                leaveBookingGuard.accept(() -> { });
            }
            closeSearch.run();
            closeMyBookings.run();
        }

        private JPanel buildNavBar() {
            var brandTitle = new JLabel("TUC Lines");
            brandTitle.setForeground(Color.WHITE);
            brandTitle.setFont(brandTitle.getFont().deriveFont(Font.BOLD, 17f));

            var brandSubtitle = new JLabel("Ακτοπλοϊκές Κρατήσεις");
            brandSubtitle.setForeground(UiTheme.NAV_TEXT);
            brandSubtitle.setFont(brandSubtitle.getFont().deriveFont(Font.PLAIN, 12f));

            var brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            brand.setOpaque(false);
            brand.add(brandTitle);
            brand.add(brandSubtitle);

            navHome.setName("navHome");
            navSearch.setName("navSearch");
            navMyBookings.setName("navMyBookings");

            var tabs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            tabs.setOpaque(false);
            tabs.add(navHome);
            tabs.add(navSearch);
            tabs.add(navMyBookings);

            var navBar = new JPanel(new BorderLayout());
            navBar.setName("mainNavBar");
            navBar.setBackground(UiTheme.NAV_BG);
            navBar.setBorder(BorderFactory.createEmptyBorder(8, 20, 6, 20));
            navBar.add(brand, BorderLayout.WEST);
            navBar.add(tabs, BorderLayout.EAST);
            return navBar;
        }

        private JPanel buildHomeScreen(JButton searchButton, JButton myBookingsButton) {
            var home = new JPanel(new BorderLayout(0, 24));
            home.setBackground(UiTheme.BACKGROUND);
            home.setBorder(BorderFactory.createEmptyBorder(36, 48, 48, 48));

            var banner = UiTheme.cardPanel();
            banner.setLayout(new BoxLayout(banner, BoxLayout.Y_AXIS));
            banner.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                    BorderFactory.createEmptyBorder(28, 32, 28, 32)));

            var title = new JLabel("TUC Lines");
            title.setForeground(UiTheme.PRIMARY);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 30f));

            var subtitle = new JLabel("Διαχείριση δρομολογίων, κρατήσεων και εισιτηρίων.");
            subtitle.setForeground(UiTheme.TEXT_SECONDARY);
            subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 14f));
            subtitle.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

            banner.add(title);
            banner.add(subtitle);
            home.add(banner, BorderLayout.NORTH);

            var cards = new JPanel(new GridLayout(1, 2, 20, 0));
            cards.setOpaque(false);
            cards.add(actionCard(
                    "Αναζήτηση & Νέα Κράτηση",
                    "Επιλογή λιμανιών, ημερομηνίας αναχώρησης και έκδοση εισιτηρίων.",
                    searchButton));
            cards.add(actionCard(
                    "Οι κρατήσεις μου",
                    "Προβολή κρατήσεων, αλλαγή κατηγορίας, διόρθωση ονόματος και ακύρωση.",
                    myBookingsButton));

            var centerWrap = new JPanel(new BorderLayout());
            centerWrap.setOpaque(false);
            centerWrap.add(cards, BorderLayout.NORTH);
            home.add(centerWrap, BorderLayout.CENTER);
            return home;
        }

        private static JPanel actionCard(String heading, String description, JButton action) {
            var card = UiTheme.cardPanel();
            card.setLayout(new BorderLayout(0, 16));
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                    BorderFactory.createEmptyBorder(22, 24, 22, 24)));

            var text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));

            var title = UiTheme.sectionLabel(heading);
            title.setFont(title.getFont().deriveFont(Font.BOLD, 16f));
            var desc = new JLabel("<html><body style='width:290px'>" + description + "</body></html>");
            desc.setForeground(UiTheme.TEXT_SECONDARY);
            desc.setFont(desc.getFont().deriveFont(Font.PLAIN, 13f));
            desc.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

            text.add(title);
            text.add(desc);
            text.add(Box.createVerticalGlue());

            var footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            footer.setOpaque(false);
            footer.add(action);

            card.add(text, BorderLayout.CENTER);
            card.add(footer, BorderLayout.SOUTH);
            return card;
        }

        void onLeaveBooking(Consumer<Runnable> guard) {
            this.leaveBookingGuard = guard == null ? Runnable::run : guard;
        }

        void onLeaveMyBookings(Consumer<Runnable> guard) {
            this.leaveMyBookingsGuard = guard == null ? Runnable::run : guard;
        }

        private void navigateTo(Runnable transition) {
            if (BOOKING.equals(activeScreen)) {
                leaveBookingGuard.accept(transition);
                return;
            }
            if (MY_BOOKINGS.equals(activeScreen)) {
                leaveMyBookingsGuard.accept(transition);
                return;
            }
            transition.run();
        }

        private void showHome(JButton focusTarget) {
            leaveCurrentNonBookingScreen();
            setActiveScreen(HOME);
            focusTarget.requestFocusInWindow();
        }

        void showSearch() {
            if (SEARCH.equals(activeScreen)) {
                return;
            }
            leaveCurrentNonBookingScreen();
            setActiveScreen(SEARCH);
            openSearch.run();
        }

        void showMyBookings() {
            if (MY_BOOKINGS.equals(activeScreen)) {
                return;
            }
            leaveCurrentNonBookingScreen();
            setActiveScreen(MY_BOOKINGS);
            openMyBookings.run();
        }

        private void leaveCurrentNonBookingScreen() {
            if (SEARCH.equals(activeScreen)) {
                closeSearch.run();
            } else if (MY_BOOKINGS.equals(activeScreen)) {
                closeMyBookings.run();
            }
        }

        private void setActiveScreen(String screen) {
            activeScreen = screen;
            layout.show(screens, screen);
            updateNavHighlight();
        }

        private void updateNavHighlight() {
            UiTheme.setNavButtonActive(navHome, HOME.equals(activeScreen));
            UiTheme.setNavButtonActive(navSearch, SEARCH.equals(activeScreen) || BOOKING.equals(activeScreen));
            UiTheme.setNavButtonActive(navMyBookings, MY_BOOKINGS.equals(activeScreen));
        }
    }
}
