package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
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

    private final JComboBox<String> origin;
    private final JComboBox<String> destination;
    private final JTextField departureDate;
    private final JButton search = new JButton("Αναζήτηση");
    private final JLabel status = new JLabel(" ");
    private final JLabel tripUpdate = new JLabel(" ");
    private final DefaultTableModel results = new DefaultTableModel(
            new String[] {"Δρομολόγιο", "Πωλήσεις", "Θέσεις καταστρώματος", "Θέσεις Ι.Χ."}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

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

        var table = new JTable(results);
        table.setName("tripResults");
        table.setFillsViewportHeight(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        var messages = new JPanel(new GridLayout(2, 1));
        messages.add(status);
        messages.add(tripUpdate);
        add(messages, BorderLayout.SOUTH);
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
                results.setRowCount(0);
                status.setText("Επίλεξε διαφορετικά λιμάνια αναχώρησης και άφιξης.");
                return;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(departureDate.getText().strip(), DATE_FORMAT);
            } catch (DateTimeParseException invalidDate) {
                results.setRowCount(0);
                status.setText("Συμπλήρωσε έγκυρη ημερομηνία στη μορφή ΗΗ/ΜΜ/ΕΕΕΕ.");
                return;
            }
            action.search(from, to, date);
        });
        departureDate.addActionListener(event -> search.doClick(0));
    }

    public void reset() {
        results.setRowCount(0);
        status.setText(" ");
        tripUpdate.setText(" ");
        setSearching(false);
    }

    public void showLoading() {
        results.setRowCount(0);
        status.setText("Αναζήτηση σε εξέλιξη…");
        tripUpdate.setText(" ");
        setSearching(true);
    }

    public void showResults(List<Availability> trips) {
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
