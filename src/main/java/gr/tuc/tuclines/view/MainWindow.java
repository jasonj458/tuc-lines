package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;

/** Κύριο παράθυρο και πλοήγηση μεταξύ αρχικής και αναζήτησης. */
public final class MainWindow extends JFrame {
    private static final String HOME = "home";
    private static final String SEARCH = "search";

    public MainWindow(TripSearchPanel search, Runnable openSearch, Runnable closeSearch) {
        super("TUC Lines");
        setName("mainWindow");
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        var layout = new CardLayout();
        var screens = new JPanel(layout);
        var home = new JPanel(new BorderLayout(0, 20));
        home.setBorder(BorderFactory.createEmptyBorder(60, 60, 60, 60));
        var title = new JLabel("TUC Lines", SwingConstants.CENTER);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 32f));
        home.add(title, BorderLayout.CENTER);

        var searchButton = new JButton("Αναζήτηση δρομολογίων");
        searchButton.setName("openTripSearch");
        searchButton.addActionListener(event -> {
            layout.show(screens, SEARCH);
            openSearch.run();
        });
        var homeActions = new JPanel();
        homeActions.add(searchButton);
        home.add(homeActions, BorderLayout.SOUTH);

        var backButton = new JButton("Αρχική");
        backButton.setName("backToHome");
        backButton.addActionListener(event -> {
            closeSearch.run();
            layout.show(screens, HOME);
            searchButton.requestFocusInWindow();
        });
        var navigation = new JPanel(new BorderLayout());
        navigation.setBorder(BorderFactory.createEmptyBorder(12, 16, 0, 16));
        navigation.add(backButton, BorderLayout.WEST);
        var searchScreen = new JPanel(new BorderLayout());
        searchScreen.add(navigation, BorderLayout.NORTH);
        searchScreen.add(search, BorderLayout.CENTER);

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                closeSearch.run();
            }
        });
        screens.add(home, HOME);
        screens.add(searchScreen, SEARCH);
        screens.setPreferredSize(new Dimension(710, 415));
        setContentPane(screens);
        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }
}
