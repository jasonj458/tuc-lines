package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** Κύριο παράθυρο και πλοήγηση μεταξύ αρχικής, αναζήτησης, κράτησης και κρατήσεων πελάτη. */
public final class MainWindow extends JFrame {
    private static final String HOME = "home";
    private static final String SEARCH = "search";
    private static final String BOOKING = "booking";
    private static final String MY_BOOKINGS = "myBookings";
    private final CardLayout layout = new CardLayout();
    private final JPanel screens = new JPanel(layout);
    private final Runnable openSearch;
    private final Runnable openMyBookings;

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch,
            BookingPanel booking, Consumer<TripSearchPanel.Selection> openBooking,
            MyBookingsPanel myBookings, Runnable openMyBookings, Runnable closeMyBookings) {
        super("TUC Lines");
        this.openSearch = openSearch;
        this.openMyBookings = openMyBookings;
        setName("mainWindow");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        var home = new JPanel(new BorderLayout(0, 20));
        home.setBackground(UiTheme.CANVAS);
        home.setBorder(BorderFactory.createEmptyBorder(48, 48, 48, 48));

        var hero = UiTheme.surfaceCard();
        hero.setLayout(new java.awt.GridBagLayout());
        var heroContent = new JPanel();
        heroContent.setOpaque(false);
        heroContent.setLayout(new javax.swing.BoxLayout(heroContent, javax.swing.BoxLayout.Y_AXIS));
        var title = new JLabel("TUC Lines", SwingConstants.CENTER);
        title.setAlignmentX(CENTER_ALIGNMENT);
        title.setForeground(UiTheme.PRIMARY);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
        var subtitle = new JLabel("Σύστημα Ακτοπλοϊκών Κρατήσεων", SwingConstants.CENTER);
        subtitle.setAlignmentX(CENTER_ALIGNMENT);
        subtitle.setForeground(UiTheme.MUTED);
        subtitle.setFont(subtitle.getFont().deriveFont(Font.PLAIN, 14f));
        subtitle.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        heroContent.add(title);
        heroContent.add(subtitle);
        hero.add(heroContent);
        home.add(hero, BorderLayout.CENTER);

        var searchButton = UiTheme.primaryButton("Αναζήτηση δρομολογίων");
        searchButton.setName("openTripSearch");
        searchButton.addActionListener(event -> showSearch());

        var myBookingsButton = new JButton("Οι κρατήσεις μου");
        myBookingsButton.setName("openMyBookings");
        myBookingsButton.addActionListener(event -> showMyBookings());

        var homeActions = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        homeActions.setOpaque(false);
        homeActions.add(searchButton);
        homeActions.add(myBookingsButton);
        home.add(homeActions, BorderLayout.SOUTH);

        var backButton = new JButton("Αρχική");
        backButton.setName("backToHome");
        backButton.addActionListener(event -> {
            closeSearch.run();
            layout.show(screens, HOME);
            searchButton.requestFocusInWindow();
        });
        var navigation = new JPanel(new BorderLayout());
        navigation.setBackground(UiTheme.CANVAS);
        navigation.setBorder(BorderFactory.createEmptyBorder(12, 16, 0, 16));
        navigation.add(backButton, BorderLayout.WEST);
        var searchScreen = new JPanel(new BorderLayout());
        searchScreen.setBackground(UiTheme.CANVAS);
        searchScreen.add(navigation, BorderLayout.NORTH);
        searchScreen.add(search, BorderLayout.CENTER);

        search.onBooking(selection -> {
            closeSearch.run();
            openBooking.accept(selection);
            layout.show(screens, BOOKING);
        });
        myBookings.onBackHome(() -> {
            closeMyBookings.run();
            layout.show(screens, HOME);
            myBookingsButton.requestFocusInWindow();
        });
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                closeSearch.run();
                closeMyBookings.run();
            }
        });
        screens.add(home, HOME);
        screens.add(searchScreen, SEARCH);
        screens.add(booking, BOOKING);
        screens.add(myBookings, MY_BOOKINGS);
        screens.setPreferredSize(new Dimension(920, 600));
        setContentPane(screens);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    public void showSearch() {
        layout.show(screens, SEARCH);
        openSearch.run();
    }

    public void showMyBookings() {
        layout.show(screens, MY_BOOKINGS);
        openMyBookings.run();
    }
}
