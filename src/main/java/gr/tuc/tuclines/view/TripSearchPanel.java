package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

public final class TripSearchPanel extends JPanel {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);

    @FunctionalInterface
    public interface SearchAction {
        void search(String origin, String destination, LocalDate departureDate);
    }

    public record Selection(String tripCode, String origin, String destination, LocalDate departureDate) {}

    private final JComboBox<String> origin;
    private final JComboBox<String> destination;
    private final JTextField departureDate;
    private final JButton search = new JButton("Αναζήτηση");
    private final JButton book = new JButton("Νέα κράτηση");
    private final JLabel status = new JLabel(" ");
    private final JLabel tripUpdate = new JLabel(" ");
    private final DefaultTableModel results = new DefaultTableModel(
            new String[] {"Δρομολόγιο", "Πωλήσεις", "Θέσεις καταστρώματος", "Θέσεις Ι.Χ."}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(results);
    private List<Availability> displayedTrips = List.of();
    private LocalDate displayedDate;

    public TripSearchPanel(List<String> ports, LocalDate initialDate) {
        super(new BorderLayout(0, 12));
        setName("tripSearchPanel");
        setBorder(BorderFactory.createEmptyBorder(12, 16, 16, 16));
        origin = new JComboBox<>(ports.toArray(String[]::new));
        destination = new JComboBox<>(ports.toArray(String[]::new));
        destination.setSelectedIndex(ports.size() > 1 ? 1 : -1);
        departureDate = new JTextField(DATE_FORMAT.format(initialDate), 10);
        origin.setName("originPort");
        destination.setName("destinationPort");
        departureDate.setName("departureDate");
        search.setName("searchTrips");
        status.setName("searchStatus");
        tripUpdate.setName("tripUpdate");

        var fields = new JPanel(new GridLayout(1, 4, 12, 0));
        fields.add(labelled("Από", origin));
        fields.add(labelled("Προς", destination));
        fields.add(labelled("Ημερομηνία (ΗΗ/ΜΜ/ΕΕΕΕ)", departureDate));
        var submit = new JPanel(new BorderLayout());
        submit.add(search, BorderLayout.SOUTH);
        fields.add(submit);

        var heading = new JLabel("Αναζήτηση δρομολογίων · Δεδομένα επίδειξης");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 19f));
        var header = new JPanel(new BorderLayout(0, 12));
        header.add(heading, BorderLayout.NORTH);
        header.add(fields, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        table.setName("tripResults");
        table.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        book.setName("bookSelectedTrip");
        book.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            book.setEnabled(row >= 0 && displayedTrips.get(table.convertRowIndexToModel(row)).salesOpen());
        });
        origin.addActionListener(event -> clearSearch());
        destination.addActionListener(event -> clearSearch());
        departureDate.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                clearSearch();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                clearSearch();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                clearSearch();
            }
        });
        add(new JScrollPane(table), BorderLayout.CENTER);
        var messages = new JPanel(new GridLayout(2, 1));
        messages.add(status);
        messages.add(tripUpdate);
        var footer = new JPanel(new BorderLayout(12, 0));
        footer.add(messages, BorderLayout.CENTER);
        footer.add(book, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
    }

    private static JPanel labelled(String text, JComponent field) {
        var group = new JPanel(new BorderLayout(0, 4));
        var label = new JLabel(text);
        label.setLabelFor(field);
        group.add(label, BorderLayout.NORTH);
        group.add(field, BorderLayout.CENTER);
        return group;
    }

    public void onSearch(SearchAction action) {
        search.addActionListener(event -> {
            var from = (String) origin.getSelectedItem();
            var to = (String) destination.getSelectedItem();
            if (from == null || to == null || from.equals(to)) {
                clearSearch();
                status.setText("Επίλεξε διαφορετικά λιμάνια αναχώρησης και άφιξης.");
                return;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(departureDate.getText().strip(), DATE_FORMAT);
            } catch (DateTimeParseException invalidDate) {
                clearSearch();
                status.setText("Συμπλήρωσε έγκυρη ημερομηνία στη μορφή ΗΗ/ΜΜ/ΕΕΕΕ.");
                return;
            }
            action.search(from, to, date);
        });
        departureDate.addActionListener(event -> search.doClick(0));
    }

    public void onBooking(Consumer<Selection> action) {
        book.addActionListener(event -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                Availability trip = displayedTrips.get(table.convertRowIndexToModel(row));
                action.accept(new Selection(trip.tripCode(), (String) origin.getSelectedItem(),
                        (String) destination.getSelectedItem(), displayedDate));
            }
        });
    }

    private void clearSearch() {
        table.clearSelection();
        displayedTrips = List.of();
        results.setRowCount(0);
        status.setText(" ");
        tripUpdate.setText(" ");
    }

    public void reset() {
        clearSearch();
        setSearching(false);
    }

    public void showLoading() {
        clearSearch();
        status.setText("Αναζήτηση σε εξέλιξη…");
        setSearching(true);
    }

    public void showResults(List<Availability> trips, LocalDate date) {
        displayedTrips = List.copyOf(trips);
        displayedDate = date;
        for (Availability trip : trips) {
            results.addRow(new Object[] {trip.tripCode(), trip.salesOpen() ? "Ανοιχτές" : "Κλειστές",
                    trip.seats(SeatCategory.DECK), trip.vehicles(VehicleCategory.CAR)});
        }
        status.setText(trips.isEmpty() ? "Δεν βρέθηκαν δρομολόγια." : "Δρομολόγια: " + trips.size());
        setSearching(false);
    }

    public void showSearchError() {
        status.setText("Η αναζήτηση απέτυχε. Δοκίμασε ξανά.");
        setSearching(false);
    }

    public void showTripUpdate() {
        tripUpdate.setText("Η κατάσταση δρομολογίου άλλαξε. Κάνε νέα αναζήτηση για ενημέρωση.");
    }

    private void setSearching(boolean searching) {
        origin.setEnabled(!searching);
        destination.setEnabled(!searching);
        departureDate.setEnabled(!searching);
        search.setEnabled(!searching);
    }
}
