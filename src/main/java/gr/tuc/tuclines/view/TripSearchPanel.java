package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.Availability;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

public final class TripSearchPanel extends JPanel {
    @FunctionalInterface
    public interface SearchAction {
        void search(String origin, String destination, LocalDate departureDate);
    }

    public record Selection(String tripCode, String origin, String destination, LocalDate departureDate) {}

    public record TripDetails(String shipName, String departureTime, String arrivalTime, String minFare) {}

    private final JComboBox<String> origin;
    private final JComboBox<String> destination;
    private final JButton swapPorts = UiTheme.secondaryButton("⇄");
    private final DatePickerField departureDate;
    private final JSpinner minPassengers = new JSpinner(new SpinnerNumberModel(1, 1, 20, 1));
    private final JSpinner minVehicles = new JSpinner(new SpinnerNumberModel(0, 0, 10, 1));
    private final JCheckBox includeNextDay = new JCheckBox("Επόμενη ημέρα");
    private final JButton search = UiTheme.primaryButton("Αναζήτηση");
    private final JButton book = UiTheme.primaryButton("Νέα κράτηση");
    private final JLabel status = new JLabel(" ");
    private final JLabel tripUpdate = new JLabel(" ");
    private final DefaultTableModel results = new DefaultTableModel(
            new String[] {"Δρομολόγιο", "Πωλήσεις", "Κατάστρωμα", "Αριθμημένες θέσεις",
                    "Δίκλινες", "Τετράκλινες", "Ι.Χ.", "Μοτοσικλέτες", "Φορτηγά",
                    "Πλοίο", "Αναχώρηση", "Άφιξη", "Από (€)"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(results);
    private List<Availability> displayedTrips = List.of();
    private LocalDate displayedDate;
    private String displayedOrigin;
    private String displayedDestination;
    private BiFunction<String, String, Set<LocalDate>> routeDatesResolver;
    private Function<String, TripDetails> tripDetailsResolver;

    public TripSearchPanel(List<String> ports, LocalDate initialDate) {
        this(ports, initialDate, Set.of());
    }

    public TripSearchPanel(List<String> ports, LocalDate initialDate, Set<LocalDate> highlightedDates) {
        super(new BorderLayout(0, 14));
        setName("tripSearchPanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(14, 20, 18, 20));
        origin = UiTheme.styleComboBox(new JComboBox<>(ports.toArray(String[]::new)));
        destination = UiTheme.styleComboBox(new JComboBox<>(ports.toArray(String[]::new)));
        destination.setSelectedIndex(ports.size() > 1 ? 1 : -1);
        departureDate = new DatePickerField(initialDate);
        departureDate.setHighlightedDates(highlightedDates);
        origin.setName("originPort");
        destination.setName("destinationPort");
        swapPorts.setName("swapPorts");
        swapPorts.setToolTipText("Εναλλαγή λιμανιών");
        swapPorts.addActionListener(event -> {
            Object from = origin.getSelectedItem();
            Object to = destination.getSelectedItem();
            origin.setSelectedItem(to);
            destination.setSelectedItem(from);
            refreshHighlightedDates();
            clearSearch();
        });
        departureDate.setFieldName("departureDate");
        minPassengers.setName("minPassengers");
        minVehicles.setName("minVehicles");
        includeNextDay.setName("includeNextDay");
        includeNextDay.setOpaque(false);
        search.setName("searchTrips");
        status.setName("searchStatus");
        status.setForeground(UiTheme.TEXT_SECONDARY);
        tripUpdate.setName("tripUpdate");
        tripUpdate.setForeground(UiTheme.WARNING);

        var fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        var gbc = new GridBagConstraints();
        gbc.gridy = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.SOUTH;

        gbc.gridx = 0;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(0, 0, 0, 8);
        fields.add(labelled("Από", origin), gbc);

        gbc.gridx = 1;
        gbc.weightx = 0.0;
        gbc.insets = new Insets(0, 0, 0, 8);
        fields.add(swapPorts, gbc);

        gbc.gridx = 2;
        gbc.weightx = 1.0;
        gbc.insets = new Insets(0, 0, 0, 12);
        fields.add(labelled("Προς", destination), gbc);

        gbc.gridx = 3;
        gbc.weightx = 1.2;
        fields.add(labelled("Ημερομηνία (ΗΗ/ΜΜ/ΕΕΕΕ)", departureDate), gbc);

        gbc.gridx = 4;
        gbc.weightx = 0.0;
        gbc.insets = new Insets(0, 0, 0, 8);
        fields.add(labelled("Επιβάτες", minPassengers), gbc);

        gbc.gridx = 5;
        gbc.weightx = 0.0;
        gbc.insets = new Insets(0, 0, 0, 8);
        fields.add(labelled("Οχήματα", minVehicles), gbc);

        gbc.gridx = 6;
        gbc.weightx = 0.0;
        gbc.insets = new Insets(0, 0, 4, 8);
        fields.add(includeNextDay, gbc);

        gbc.gridx = 7;
        gbc.weightx = 0.0;
        gbc.insets = new Insets(0, 0, 0, 0);
        fields.add(search, gbc);

        var filterCard = UiTheme.cardPanel();
        filterCard.setLayout(new BorderLayout());
        filterCard.add(fields, BorderLayout.CENTER);

        var heading = UiTheme.titleLabel("Αναζήτηση δρομολογίων");
        var header = new JPanel(new BorderLayout(0, 12));
        header.setOpaque(false);
        header.add(heading, BorderLayout.NORTH);
        header.add(filterCard, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        table.setName("tripResults");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        UiTheme.styleTable(table);
        for (int column = 2; column <= 8; column++) {
            UiTheme.rightAlignColumn(table, column);
        }
        UiTheme.rightAlignColumn(table, 12);
        table.getColumnModel().getColumn(0).setPreferredWidth(140);
        table.getColumnModel().getColumn(3).setPreferredWidth(135);
        table.getColumnModel().getColumn(9).setPreferredWidth(110);
        table.getColumnModel().getColumn(10).setPreferredWidth(105);
        table.getColumnModel().getColumn(11).setPreferredWidth(105);
        book.setName("bookSelectedTrip");
        book.setEnabled(false);
        table.getSelectionModel().addListSelectionListener(event -> {
            int row = table.getSelectedRow();
            book.setEnabled(row >= 0 && displayedTrips.get(table.convertRowIndexToModel(row)).salesOpen());
        });
        origin.addItemListener(event -> {
            refreshHighlightedDates();
            clearSearch();
        });
        destination.addItemListener(event -> {
            refreshHighlightedDates();
            clearSearch();
        });
        departureDate.addDateChangeListener(this::clearSearch);

        var scroll = UiTheme.styleScrollPane(new JScrollPane(table));
        add(scroll, BorderLayout.CENTER);

        var messages = new JPanel(new GridLayout(2, 1));
        messages.setOpaque(false);
        messages.add(status);
        messages.add(tripUpdate);
        var footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.add(messages, BorderLayout.CENTER);
        footer.add(book, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);
    }

    private static JPanel labelled(String text, JComponent field) {
        var group = new JPanel(new BorderLayout(0, 4));
        group.setOpaque(false);
        var label = UiTheme.hintLabel(text);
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
                date = departureDate.parseDate();
            } catch (DateTimeParseException invalidDate) {
                clearSearch();
                status.setText("Συμπλήρωσε έγκυρη ημερομηνία στη μορφή ΗΗ/ΜΜ/ΕΕΕΕ.");
                return;
            }
            action.search(from, to, date);
        });
        departureDate.addActionListener(event -> search.doClick(0));
    }

    public void setCriteria(String originLabel, String destinationLabel, LocalDate date) {
        if (originLabel != null) {
            origin.setSelectedItem(originLabel);
            displayedOrigin = originLabel;
        }
        if (destinationLabel != null) {
            destination.setSelectedItem(destinationLabel);
            displayedDestination = destinationLabel;
        }
        if (date != null) {
            departureDate.setDate(date);
            displayedDate = date;
        }
    }

    public void setRouteDatesResolver(BiFunction<String, String, Set<LocalDate>> resolver) {
        this.routeDatesResolver = resolver;
        refreshHighlightedDates();
    }

    public void setTripDetailsResolver(Function<String, TripDetails> resolver) {
        this.tripDetailsResolver = resolver;
    }

    public boolean isIncludeNextDay() {
        return includeNextDay.isSelected();
    }

    public void updateAvailableDates(Set<LocalDate> dates) {
        departureDate.setHighlightedDates(dates);
    }

    private Set<LocalDate> availableDatesForCurrentRoute() {
        if (routeDatesResolver == null) {
            return Set.of();
        }
        var from = (String) origin.getSelectedItem();
        var to = (String) destination.getSelectedItem();
        if (from == null || to == null || from.equals(to)) {
            return Set.of();
        }
        Set<LocalDate> dates = routeDatesResolver.apply(from, to);
        return dates == null ? Set.of() : dates;
    }

    private void refreshHighlightedDates() {
        if (routeDatesResolver != null) {
            departureDate.setHighlightedDates(availableDatesForCurrentRoute());
        }
    }

    public void onBooking(Consumer<Selection> action) {
        book.addActionListener(event -> {
            int row = table.getSelectedRow();
            if (row >= 0) {
                Availability trip = displayedTrips.get(table.convertRowIndexToModel(row));
                String from = displayedOrigin != null ? displayedOrigin : (String) origin.getSelectedItem();
                String to = displayedDestination != null ? displayedDestination : (String) destination.getSelectedItem();
                action.accept(new Selection(trip.tripCode(), from, to, displayedDate));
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
        departureDate.closePopup();
        clearSearch();
        setSearching(false);
    }

    public void showLoading() {
        displayedOrigin = (String) origin.getSelectedItem();
        displayedDestination = (String) destination.getSelectedItem();
        clearSearch();
        status.setText("Αναζήτηση σε εξέλιξη…");
        setSearching(true);
    }

    void showBookingUnavailable() {
        status.setText("Η νέα κράτηση είναι διαθέσιμη από λογαριασμό πελάτη.");
    }

    public void showResults(List<Availability> trips, LocalDate date) {
        int neededPassengers = (Integer) minPassengers.getValue();
        int neededVehicles = (Integer) minVehicles.getValue();
        boolean filterActive = neededPassengers > 1 || neededVehicles > 0;
        List<Availability> filtered = !filterActive ? trips : trips.stream()
                .filter(t -> totalPassengerCapacity(t) >= neededPassengers && totalVehicleCapacity(t) >= neededVehicles)
                .toList();
        displayedTrips = List.copyOf(filtered);
        displayedDate = date;
        for (Availability trip : filtered) {
            TripDetails details = tripDetailsResolver == null ? null : tripDetailsResolver.apply(trip.tripCode());
            results.addRow(new Object[] {trip.tripCode(), trip.salesOpen() ? "Ανοιχτές" : "Κλειστές",
                    trip.seats(SeatCategory.DECK), trip.seats(SeatCategory.NUMBERED_SEAT),
                    trip.seats(SeatCategory.CABIN_2_BED), trip.seats(SeatCategory.CABIN_4_BED),
                    trip.vehicles(VehicleCategory.CAR), trip.vehicles(VehicleCategory.MOTORCYCLE),
                    trip.vehicles(VehicleCategory.TRUCK),
                    details != null ? details.shipName() : "—",
                    details != null ? details.departureTime() : "—",
                    details != null ? details.arrivalTime() : "—",
                    details != null ? details.minFare() : "—"});
        }
        if (filtered.isEmpty()) {
            if (!trips.isEmpty()) {
                status.setText("Δεν βρέθηκαν δρομολόγια με επαρκείς θέσεις για " + neededPassengers
                        + " επιβάτες και " + neededVehicles + " οχήματα.");
            } else if (routeDatesResolver != null) {
                Set<LocalDate> routeDates = availableDatesForCurrentRoute();
                if (routeDates.isEmpty()) {
                    status.setText("Δεν υπάρχουν διαθέσιμα δρομολόγια για αυτή τη διαδρομή.");
                } else {
                    String formatted = routeDates.stream()
                            .sorted()
                            .limit(5)
                            .map(DatePickerField.DATE_FORMAT::format)
                            .collect(Collectors.joining(", "));
                    status.setText("Δεν βρέθηκαν δρομολόγια για αυτή την ημερομηνία. Διαθέσιμες: " + formatted);
                }
            } else {
                status.setText("Δεν βρέθηκαν δρομολόγια.");
            }
        } else {
            status.setText("Δρομολόγια: " + filtered.size());
        }
        setSearching(false);
    }

    private static int totalPassengerCapacity(Availability a) {
        return a.seats(SeatCategory.DECK) + a.seats(SeatCategory.NUMBERED_SEAT)
                + a.seats(SeatCategory.CABIN_2_BED) * 2 + a.seats(SeatCategory.CABIN_4_BED) * 4;
    }

    private static int totalVehicleCapacity(Availability a) {
        return a.vehicles(VehicleCategory.CAR) + a.vehicles(VehicleCategory.MOTORCYCLE)
                + a.vehicles(VehicleCategory.TRUCK);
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
        swapPorts.setEnabled(!searching);
        departureDate.setEnabled(!searching);
        minPassengers.setEnabled(!searching);
        minVehicles.setEnabled(!searching);
        includeNextDay.setEnabled(!searching);
        search.setEnabled(!searching);
    }
}
