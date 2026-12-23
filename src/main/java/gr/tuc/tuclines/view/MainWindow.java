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
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;

import gr.tuc.tuclines.interfaces.AccountService.AccountInfo;
import gr.tuc.tuclines.interfaces.AccountService.Role;

/** Κύριο παράθυρο και πλοήγηση μεταξύ αρχικής, αναζήτησης, κράτησης, κρατήσεων, προφίλ και ειδοποιήσεων. */
public final class MainWindow extends JFrame {
    private static final String HOME = "home";
    private static final String SEARCH = "search";
    private static final String BOOKING = "booking";
    private static final String MY_BOOKINGS = "myBookings";
    private static final String AUTH = "auth";
    private static final String PROFILE = "profile";
    private static final String NOTIFICATIONS = "notifications";

    private final Shell shell;

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
            BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
            MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings) {
        this(search, openSearch, closeSearch, booking, openBooking,
                myBookings, openMyBookings, closeMyBookings,
                null, () -> { }, () -> { },
                null, () -> { }, () -> { },
                null, () -> { }, () -> { },
                () -> { }, () -> true);
    }

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
            BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
            MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings,
            AuthPanel auth, Runnable openAuth, Runnable closeAuth,
            ProfilePanel profile, Runnable openProfile, Runnable closeProfile,
            NotificationsPanel notifications, Runnable openNotifications, Runnable closeNotifications,
            Runnable onLogout) {
        this(search, openSearch, closeSearch, booking, openBooking,
                myBookings, openMyBookings, closeMyBookings,
                auth, openAuth, closeAuth,
                profile, openProfile, closeProfile,
                notifications, openNotifications, closeNotifications,
                onLogout, null);
    }

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
            BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
            MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings,
            AuthPanel auth, Runnable openAuth, Runnable closeAuth,
            ProfilePanel profile, Runnable openProfile, Runnable closeProfile,
            NotificationsPanel notifications, Runnable openNotifications, Runnable closeNotifications,
            Runnable onLogout, BooleanSupplier bookingAuthorizer) {
        super("TUC Lines");
        this.shell = new Shell(search, openSearch, closeSearch, booking, openBooking,
                myBookings, openMyBookings, closeMyBookings,
                auth, openAuth, closeAuth,
                profile, openProfile, closeProfile,
                notifications, openNotifications, closeNotifications,
                onLogout, bookingAuthorizer);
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
        setMinimumSize(new Dimension(960, 640));
        setLocationRelativeTo(null);
    }

    public void onLeaveBooking(Consumer<Runnable> guard) {
        shell.onLeaveBooking(guard);
    }

    public void keepPendingBookingsOnClose() {
        shell.keepPendingBookingsOnClose = true;
    }

    public void onLeaveMyBookings(Consumer<Runnable> guard) {
        shell.onLeaveMyBookings(guard);
    }

    public void onLeaveProfile(Consumer<Runnable> guard) {
        shell.onLeaveProfile(guard);
    }

    public void onLeaveAuth(Consumer<Runnable> guard) {
        shell.onLeaveAuth(guard);
    }

    public void onOpenSimulation(Runnable action) {
        shell.simulationAction = action;
        shell.rebuildHomeCards();
    }

    public void onOpenFleet(Runnable action) {
        shell.fleetAction = action;
        shell.rebuildHomeCards();
    }

    public void onOpenReports(Runnable action) {
        shell.reportsAction = action;
        shell.rebuildHomeCards();
    }

    public void onOpenPortOperations(Runnable action) {
        shell.portOperationsAction = action;
        shell.rebuildHomeCards();
    }

    public void setSession(AccountInfo session) {
        shell.setSession(session);
    }

    public void showHome() {
        shell.showHome();
    }

    public void finishSignIn() {
        shell.finishSignIn();
    }

    public void showSearch() {
        shell.showSearch();
    }

    public void showMyBookings() {
        shell.showMyBookings();
    }

    public void openRestoredBooking(Runnable open) {
        shell.navigateTo(() -> {
            shell.leaveCurrentNonBookingScreen();
            shell.setActiveScreen(BOOKING);
            open.run();
        });
    }

    public void showAuth() {
        shell.showAuth();
    }

    public void showAuth(String promptMessage) {
        shell.showAuth(promptMessage);
    }

    public void showProfile() {
        shell.showProfile();
    }

    public void showNotifications() {
        shell.showNotifications();
    }

    static final class Shell extends JPanel {
        private final CardLayout layout = new CardLayout();
        private final JPanel screens = new JPanel(layout);
        private final JPanel homeCards = new JPanel();
        private boolean keepPendingBookingsOnClose;
        private Runnable simulationAction;
        private Runnable fleetAction;
        private Runnable reportsAction;
        private Runnable portOperationsAction;
        private final Runnable openSearch;
        private final Runnable closeSearch;
        private final Consumer<TripSearchPanel.Selection> openBooking;
        private final Runnable openMyBookings;
        private final Runnable closeMyBookings;
        private final AuthPanel authPanel;
        private final Runnable openAuth;
        private final Runnable closeAuth;
        private final Runnable openProfile;
        private final Runnable closeProfile;
        private final Runnable openNotifications;
        private final Runnable closeNotifications;
        private final Runnable onLogout;
        private final boolean authEnabled;

        private final JButton navHome = UiTheme.navButton("Αρχική");
        private final JButton navSearch = UiTheme.navButton("Αναζήτηση");
        private final JButton navMyBookings = UiTheme.navButton("Οι κρατήσεις μου");
        private final JButton navProfile = UiTheme.navButton("Προφίλ");
        private final JButton navNotifications = UiTheme.navButton("Ειδοποιήσεις");
        private final JButton navAuth = UiTheme.navButton("Σύνδεση / Εγγραφή");
        private final JLabel sessionBadge = new JLabel(" ");
        private final JButton navLogout = UiTheme.navButton("Αποσύνδεση");

        private final JButton searchButton = UiTheme.primaryButton("Αναζήτηση δρομολογίων");
        private final JButton myBookingsButton = UiTheme.secondaryButton("Οι κρατήσεις μου");
        private final JButton profileButton = UiTheme.secondaryButton("Το Προφίλ μου");
        private final JButton notificationsButton = UiTheme.secondaryButton("Ιστορικό Ειδοποιήσεων");
        private final JButton authButton = UiTheme.secondaryButton("Σύνδεση / Εγγραφή");

        private AccountInfo currentSession;
        private TripSearchPanel.Selection bookingAfterSignIn;
        private String activeScreen = HOME;
        private Consumer<Runnable> leaveBookingGuard = Runnable::run;
        private Consumer<Runnable> leaveMyBookingsGuard = Runnable::run;
        private Consumer<Runnable> leaveProfileGuard = Runnable::run;
        private Consumer<Runnable> leaveAuthGuard = Runnable::run;

        Shell(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
                BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
                MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings) {
            this(search, openSearch, closeSearch, booking, openBooking,
                    myBookings, openMyBookings, closeMyBookings,
                    null, () -> { }, () -> { },
                    null, () -> { }, () -> { },
                    null, () -> { }, () -> { },
                    () -> { }, () -> true);
        }

        Shell(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
                BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
                MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings,
                AuthPanel auth, Runnable openAuth, Runnable closeAuth,
                ProfilePanel profile, Runnable openProfile, Runnable closeProfile,
                NotificationsPanel notifications, Runnable openNotifications, Runnable closeNotifications,
                Runnable onLogout) {
            this(search, openSearch, closeSearch, booking, openBooking,
                    myBookings, openMyBookings, closeMyBookings,
                    auth, openAuth, closeAuth,
                    profile, openProfile, closeProfile,
                    notifications, openNotifications, closeNotifications,
                    onLogout, null);
        }

        Shell(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
                BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
                MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings,
                AuthPanel auth, Runnable openAuth, Runnable closeAuth,
                ProfilePanel profile, Runnable openProfile, Runnable closeProfile,
                NotificationsPanel notifications, Runnable openNotifications, Runnable closeNotifications,
                Runnable onLogout, BooleanSupplier bookingAuthorizer) {
            super(new BorderLayout());
            this.openSearch = openSearch;
            this.closeSearch = closeSearch;
            this.openBooking = openBooking;
            this.openMyBookings = openMyBookings;
            this.closeMyBookings = closeMyBookings;
            this.authPanel = auth;
            this.openAuth = openAuth == null ? () -> { } : openAuth;
            this.closeAuth = closeAuth == null ? () -> { } : closeAuth;
            this.openProfile = openProfile == null ? () -> { } : openProfile;
            this.closeProfile = closeProfile == null ? () -> { } : closeProfile;
            this.openNotifications = openNotifications == null ? () -> { } : openNotifications;
            this.closeNotifications = closeNotifications == null ? () -> { } : closeNotifications;
            this.onLogout = onLogout == null ? () -> { } : onLogout;
            this.authEnabled = auth != null;

            var navBar = buildNavBar();

            searchButton.setName("openTripSearch");
            searchButton.addActionListener(event -> navigateTo(this::showSearch));

            myBookingsButton.setName("openMyBookings");
            myBookingsButton.addActionListener(event -> navigateTo(this::showMyBookings));

            profileButton.setName("openProfile");
            profileButton.addActionListener(event -> navigateTo(this::showProfile));

            notificationsButton.setName("openNotifications");
            notificationsButton.addActionListener(event -> navigateTo(this::showNotifications));

            authButton.setName("openAuth");
            authButton.addActionListener(event -> navigateTo(this::showAuth));

            var home = buildHomeScreen();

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
                if (authEnabled && bookingAuthorizer != null && !bookingAuthorizer.getAsBoolean()) {
                    if (currentSession == null) {
                        bookingAfterSignIn = selection;
                        showAuth("Συνδεθείτε ως πελάτης για να ολοκληρώσετε κράτηση.");
                    } else {
                        search.showBookingUnavailable();
                    }
                    return;
                }
                showBooking(selection);
            });
            myBookings.onBackHome(() -> navigateTo(() -> showHome(myBookingsButton)));
            if (profile != null) {
                profile.onBackHome(() -> navigateTo(() -> showHome(profileButton)));
            }
            if (notifications != null) {
                notifications.onBackHome(() -> navigateTo(() -> showHome(notificationsButton)));
            }

            navHome.addActionListener(event -> navigateTo(() -> showHome(searchButton)));
            navSearch.addActionListener(event -> navigateTo(this::showSearch));
            navMyBookings.addActionListener(event -> navigateTo(this::showMyBookings));
            navProfile.addActionListener(event -> navigateTo(this::showProfile));
            navNotifications.addActionListener(event -> navigateTo(this::showNotifications));
            navAuth.addActionListener(event -> navigateTo(this::showAuth));
            navLogout.addActionListener(event -> navigateTo(() -> {
                leaveCurrentNonBookingScreen();
                this.onLogout.run();
            }));

            screens.add(home, HOME);
            screens.add(searchScreen, SEARCH);
            screens.add(booking, BOOKING);
            screens.add(myBookings, MY_BOOKINGS);
            if (auth != null) {
                screens.add(auth, AUTH);
            }
            if (profile != null) {
                screens.add(profile, PROFILE);
            }
            if (notifications != null) {
                screens.add(notifications, NOTIFICATIONS);
            }

            setBackground(UiTheme.BACKGROUND);
            add(navBar, BorderLayout.NORTH);
            add(screens, BorderLayout.CENTER);
            setPreferredSize(new Dimension(1040, 680));

            if (!authEnabled) {
                currentSession = new AccountInfo("demo", Role.CUSTOMER);
            }
            syncRoleUi();
            updateNavHighlight();
        }

        void onWindowClosed() {
            if (BOOKING.equals(activeScreen) && !keepPendingBookingsOnClose) {
                leaveBookingGuard.accept(() -> { });
            }
            closeSearch.run();
            closeMyBookings.run();
            closeAuth.run();
            closeProfile.run();
            closeNotifications.run();
        }

        private JPanel buildNavBar() {
            var brandTitle = new JLabel("TUC Lines");
            brandTitle.setForeground(Color.WHITE);
            brandTitle.setFont(brandTitle.getFont().deriveFont(Font.BOLD, 17f));

            var brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
            brand.setOpaque(false);
            brand.add(brandTitle);

            navHome.setName("navHome");
            navSearch.setName("navSearch");
            navMyBookings.setName("navMyBookings");
            navProfile.setName("navProfile");
            navNotifications.setName("navNotifications");
            navAuth.setName("navAuth");
            navLogout.setName("navLogout");
            sessionBadge.setName("sessionBadge");
            sessionBadge.setForeground(UiTheme.NAV_ACCENT);
            sessionBadge.setFont(sessionBadge.getFont().deriveFont(Font.BOLD, 12f));
            sessionBadge.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 4));

            var tabs = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
            tabs.setOpaque(false);
            tabs.add(navHome);
            tabs.add(navSearch);
            tabs.add(navMyBookings);
            tabs.add(navProfile);
            tabs.add(navNotifications);
            tabs.add(navAuth);
            tabs.add(sessionBadge);
            tabs.add(navLogout);

            var navBar = new JPanel(new BorderLayout());
            navBar.setName("mainNavBar");
            navBar.setBackground(UiTheme.NAV_BG);
            navBar.setBorder(BorderFactory.createEmptyBorder(8, 20, 6, 20));
            navBar.add(brand, BorderLayout.WEST);
            navBar.add(tabs, BorderLayout.EAST);
            return navBar;
        }

        private JPanel buildHomeScreen() {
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

            homeCards.setOpaque(false);
            var centerWrap = new JPanel(new BorderLayout());
            centerWrap.setOpaque(false);
            centerWrap.add(homeCards, BorderLayout.NORTH);
            home.add(centerWrap, BorderLayout.CENTER);
            return home;
        }

        private void rebuildHomeCards() {
            homeCards.removeAll();
            if (!authEnabled) {
                homeCards.setLayout(new GridLayout(1, 2, 20, 20));
                homeCards.add(actionCard(
                        "Αναζήτηση & Νέα Κράτηση",
                        "Επιλογή λιμανιών, ημερομηνίας αναχώρησης και έκδοση εισιτηρίων.",
                        searchButton));
                homeCards.add(actionCard(
                        "Οι κρατήσεις μου",
                        "Προβολή κρατήσεων, αλλαγή κατηγορίας, διόρθωση ονόματος και ακύρωση.",
                        myBookingsButton));
            } else if (currentSession == null) {
                homeCards.setLayout(new GridLayout(1, 2, 20, 20));
                homeCards.add(actionCard(
                        "Αναζήτηση δρομολογίων",
                        "Επιλογή λιμανιών, ημερομηνίας αναχώρησης και έλεγχος διαθεσιμότητας.",
                        searchButton));
                homeCards.add(actionCard(
                        "Σύνδεση / Εγγραφή",
                        "Σύνδεση στον λογαριασμό σας ή δημιουργία νέου λογαριασμού πελάτη.",
                        authButton));
            } else if (currentSession.role() == Role.CUSTOMER) {
                homeCards.setLayout(new GridLayout(2, 2, 20, 20));
                homeCards.add(actionCard(
                        "Αναζήτηση & Νέα Κράτηση",
                        "Επιλογή λιμανιών, ημερομηνίας αναχώρησης και έκδοση εισιτηρίων.",
                        searchButton));
                homeCards.add(actionCard(
                        "Οι κρατήσεις μου",
                        "Προβολή κρατήσεων, αλλαγή κατηγορίας, διόρθωση ονόματος και ακύρωση.",
                        myBookingsButton));
                homeCards.add(actionCard(
                        "Το Προφίλ μου",
                        "Ενημέρωση στοιχείων επικοινωνίας, ειδοποιήσεων και μεθόδων πληρωμής.",
                        profileButton));
                homeCards.add(actionCard(
                        "Ιστορικό Ειδοποιήσεων",
                        "Προβολή όλων των ειδοποιήσεων για τα δρομολόγια και τις κρατήσεις σας.",
                        notificationsButton));
            } else if (currentSession.role() == Role.PORT_STAFF) {
                homeCards.setLayout(new GridLayout(0, 2, 20, 20));
                homeCards.add(infoCard(
                        "Προσωπικό Λιμένα",
                        "Επιβεβαίωση check-in και παρακολούθηση επιβίβασης λιμένα ("
                                + escapeHtml(currentSession.username()) + ")."));
                homeCards.add(actionCard(
                        "Δρομολόγια & Διαθεσιμότητα",
                        "Αναζήτηση δρομολογίων και έλεγχος διαθεσιμότητας θέσεων/οχημάτων.",
                        searchButton));
                if (portOperationsAction != null) {
                    var portOperations = UiTheme.primaryButton("Λειτουργίες λιμένα");
                    portOperations.setName("openPortOperations");
                    portOperations.addActionListener(event -> portOperationsAction.run());
                    homeCards.add(actionCard("Λειτουργίες λιμένα",
                            "Check-in εισιτηρίων και καταχώριση αναχώρησης ή άφιξης.", portOperations));
                }
            } else {
                homeCards.setLayout(new GridLayout(0, 2, 20, 20));
                homeCards.add(infoCard(
                        "Διαχειριστής Συστήματος",
                        "Διαχείριση δικτύου δρομολογίων, πρακτορείων και ρυθμίσεων ("
                                + escapeHtml(currentSession.username()) + ")."));
                homeCards.add(actionCard(
                        "Δρομολόγια & Διαθεσιμότητα",
                        "Προβολή δρομολογίων, διαθεσιμότητας και καταστάσεων απόπλου.",
                        searchButton));
                if (simulationAction != null) {
                    var simulation = UiTheme.primaryButton("Προσομοίωση");
                    simulation.setName("openSimulation");
                    simulation.addActionListener(event -> simulationAction.run());
                    homeCards.add(actionCard("Ωριαία προσομοίωση",
                            "Επιλογή σεναρίου και εκτέλεση ωριαίων βημάτων.", simulation));
                }
                if (fleetAction != null) {
                    var fleet = UiTheme.primaryButton("Στόλος και τιμοκατάλογοι");
                    fleet.setName("openFleet");
                    fleet.addActionListener(event -> fleetAction.run());
                    homeCards.add(actionCard("Διαχείριση στόλου και ναύλων",
                            "Πλοία, χωρητικότητα, ανάθεση δρομολογίων και εποχικοί ναύλοι.", fleet));
                }
                if (reportsAction != null) {
                    var reports = UiTheme.primaryButton("Αναφορές & Εκκρεμότητες");
                    reports.setName("openAdminReports");
                    reports.addActionListener(event -> reportsAction.run());
                    homeCards.add(actionCard("Αναφορές & Εκκρεμότητες",
                            "Πωλήσεις, πληρωμές, καρτέλες πρακτορείων και επανάληψη εκκρεμών κλήσεων.", reports));
                }
            }
            homeCards.revalidate();
            homeCards.repaint();
        }

        private static JPanel infoCard(String heading, String description) {
            var card = UiTheme.cardPanel();
            card.setName("roleInfoCard");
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
            card.add(text, BorderLayout.CENTER);
            return card;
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

        void setSession(AccountInfo session) {
            this.currentSession = session;
            syncRoleUi();
            updateNavHighlight();
        }

        private void syncRoleUi() {
            boolean customer = currentSession != null && currentSession.role() == Role.CUSTOMER;
            boolean loggedIn = authEnabled && currentSession != null;

            navMyBookings.setVisible(customer);
            navProfile.setVisible(authEnabled && customer);
            navNotifications.setVisible(authEnabled && customer);
            navAuth.setVisible(authEnabled && !loggedIn);
            sessionBadge.setVisible(loggedIn);
            navLogout.setVisible(loggedIn);
            if (loggedIn) {
                sessionBadge.setText(currentSession.username() + " (" + UiTheme.roleLabel(currentSession.role()) + ")");
            } else {
                sessionBadge.setText(" ");
            }
            rebuildHomeCards();
        }

        void onLeaveBooking(Consumer<Runnable> guard) {
            this.leaveBookingGuard = guard == null ? Runnable::run : guard;
        }

        void onLeaveMyBookings(Consumer<Runnable> guard) {
            this.leaveMyBookingsGuard = guard == null ? Runnable::run : guard;
        }

        void onLeaveProfile(Consumer<Runnable> guard) {
            this.leaveProfileGuard = guard == null ? Runnable::run : guard;
        }

        void onLeaveAuth(Consumer<Runnable> guard) {
            this.leaveAuthGuard = guard == null ? Runnable::run : guard;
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
            if (PROFILE.equals(activeScreen)) {
                leaveProfileGuard.accept(transition);
                return;
            }
            if (AUTH.equals(activeScreen)) {
                leaveAuthGuard.accept(transition);
                return;
            }
            transition.run();
        }

        void finishSignIn() {
            var selection = bookingAfterSignIn;
            if (selection != null && currentSession != null && currentSession.role() == Role.CUSTOMER) {
                showBooking(selection);
            } else {
                showHome();
            }
        }

        private void showBooking(TripSearchPanel.Selection selection) {
            openBooking.accept(selection);
            leaveCurrentNonBookingScreen();
            setActiveScreen(BOOKING);
        }

        void showHome() {
            showHome(searchButton);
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

        void showAuth() {
            showAuth(null);
        }

        void showAuth(String promptMessage) {
            if (!authEnabled) {
                return;
            }
            if (!AUTH.equals(activeScreen)) {
                leaveCurrentNonBookingScreen();
                setActiveScreen(AUTH);
                openAuth.run();
            }
            if (promptMessage != null && !promptMessage.isBlank()) {
                authPanel.showInfo(promptMessage);
            }
        }

        void showProfile() {
            if (!authEnabled || PROFILE.equals(activeScreen)) {
                return;
            }
            leaveCurrentNonBookingScreen();
            setActiveScreen(PROFILE);
            openProfile.run();
        }

        void showNotifications() {
            if (!authEnabled || NOTIFICATIONS.equals(activeScreen)) {
                return;
            }
            leaveCurrentNonBookingScreen();
            setActiveScreen(NOTIFICATIONS);
            openNotifications.run();
        }

        private void leaveCurrentNonBookingScreen() {
            if (SEARCH.equals(activeScreen)) {
                closeSearch.run();
            } else if (MY_BOOKINGS.equals(activeScreen)) {
                closeMyBookings.run();
            } else if (AUTH.equals(activeScreen)) {
                bookingAfterSignIn = null;
                closeAuth.run();
            } else if (PROFILE.equals(activeScreen)) {
                closeProfile.run();
            } else if (NOTIFICATIONS.equals(activeScreen)) {
                closeNotifications.run();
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
            UiTheme.setNavButtonActive(navProfile, PROFILE.equals(activeScreen));
            UiTheme.setNavButtonActive(navNotifications, NOTIFICATIONS.equals(activeScreen));
            UiTheme.setNavButtonActive(navAuth, AUTH.equals(activeScreen));
            UiTheme.setNavButtonActive(navLogout, false);
        }

        private static String escapeHtml(String text) {
            if (text == null) {
                return "";
            }
            return text.replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                    .replace("\"", "&quot;")
                    .replace("'", "&#39;");
        }
    }
}
