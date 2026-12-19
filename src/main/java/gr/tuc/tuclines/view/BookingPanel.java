package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.DefaultCellEditor;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.BookingConfirmation;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PendingBooking;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/** Φόρμα κράτησης, κλειδωμένη τιμή και αποτέλεσμα έκδοσης. */
public final class BookingPanel extends JPanel {
    private static final String FORM = "form";
    private static final String PAYMENT = "payment";
    private static final String ISSUED = "issued";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");
    private static final Map<Object, String> LABELS = Map.ofEntries(
            Map.entry(PassengerCategory.ADULT, "Ενήλικας"),
            Map.entry(PassengerCategory.INFANT, "Βρέφος"),
            Map.entry(PassengerCategory.CHILD, "Παιδί"),
            Map.entry(PassengerCategory.STUDENT, "Φοιτητής"),
            Map.entry(PassengerCategory.ISLAND_RESIDENT, "Νησιώτης"),
            Map.entry(PassengerCategory.LARGE_FAMILY, "Πολύτεκνος"),
            Map.entry(PassengerCategory.DISABLED, "ΑμεΑ"),
            Map.entry(PassengerCategory.DISABLED_COMPANION, "Συνοδός ΑμεΑ"),
            Map.entry(SeatCategory.DECK, "Κατάστρωμα"),
            Map.entry(SeatCategory.NUMBERED_SEAT, "Αριθμημένη θέση"),
            Map.entry(SeatCategory.CABIN_2_BED, "Δίκλινη καμπίνα"),
            Map.entry(SeatCategory.CABIN_4_BED, "Τετράκλινη καμπίνα"),
            Map.entry(VehicleCategory.CAR, "Ι.Χ."),
            Map.entry(VehicleCategory.MOTORCYCLE, "Μοτοσικλέτα"),
            Map.entry(VehicleCategory.TRUCK, "Φορτηγό"));

    private final CardLayout layout = new CardLayout();
    private final JPanel stages = new JPanel(layout);
    private final JLabel trip = new JLabel();
    private final JLabel status = new JLabel(" ");
    private final JButton back = new JButton("Αποτελέσματα αναζήτησης");
    private final JButton reserve = UiTheme.primaryButton("Δέσμευση θέσεων");
    private final JButton pay = UiTheme.primaryButton("Πληρωμή και έκδοση");
    private final JComboBox<String> method = new JComboBox<>(new String[] {"Κάρτα", "IRIS"});
    private final JTextArea paymentDetails = summaryArea();
    private final JTextArea issuedDetails = summaryArea();
    private final DefaultTableModel passengers = new DefaultTableModel(
            new String[] {"Ονοματεπώνυμο", "Γέννηση (ΗΗ/ΜΜ/ΕΕΕΕ)", "Κατηγορία", "Θέση"}, 0);
    private final DefaultTableModel vehicles = new DefaultTableModel(
            new String[] {"Κατηγορία", "Πινακίδα", "Αριθμός επιβάτη-οδηγού"}, 0);
    private final JTable passengerTable = new JTable(passengers);
    private final JTable vehicleTable = new JTable(vehicles);
    private final List<JButton> rowButtons = new ArrayList<>();
    private boolean paymentAvailable;

    public BookingPanel() {
        super(new BorderLayout(0, 12));
        setName("bookingPanel");
        setBackground(UiTheme.CANVAS);
        setBorder(BorderFactory.createEmptyBorder(14, 20, 18, 20));
        trip.setName("bookingTrip");
        trip.setFont(trip.getFont().deriveFont(Font.BOLD, 16f));
        trip.setForeground(UiTheme.INK);
        status.setName("bookingStatus");
        status.setForeground(UiTheme.MUTED);
        back.setName("returnToResults");
        reserve.setName("reserveBooking");
        pay.setName("confirmBooking");
        method.setName("paymentMethod");
        paymentDetails.setName("lockedQuote");
        issuedDetails.setName("issuedTickets");
        passengerTable.setName("bookingPassengers");
        vehicleTable.setName("bookingVehicles");
        UiTheme.styleTable(passengerTable);
        UiTheme.styleTable(vehicleTable);
        choices(passengerTable, 2, PassengerCategory.values());
        choices(passengerTable, 3, SeatCategory.values());
        choices(vehicleTable, 0, VehicleCategory.values());

        var header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        header.add(back, BorderLayout.WEST);
        header.add(trip, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);

        stages.setOpaque(false);
        var form = new JPanel(new BorderLayout(0, 10));
        form.setOpaque(false);
        var lists = new JPanel(new GridLayout(2, 1, 0, 10));
        lists.setOpaque(false);
        lists.add(rows("Επιβάτες", passengerTable, passengers,
                () -> new Object[] {"", "", PassengerCategory.ADULT, SeatCategory.DECK}, 1, "Passenger"));
        lists.add(rows("Οχήματα (προαιρετικά)", vehicleTable, vehicles,
                () -> new Object[] {VehicleCategory.CAR, "", 1}, 0, "Vehicle"));
        form.add(lists, BorderLayout.CENTER);
        form.add(actions(reserve), BorderLayout.SOUTH);
        stages.add(form, FORM);

        var payment = new JPanel(new BorderLayout(0, 10));
        payment.setOpaque(false);
        var paymentScroll = new JScrollPane(paymentDetails);
        paymentScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        payment.add(paymentScroll, BorderLayout.CENTER);
        var methodLabel = UiTheme.mutedLabel("Δοκιμαστικός τρόπος πληρωμής");
        methodLabel.setLabelFor(method);
        payment.add(actions(methodLabel, method, pay), BorderLayout.SOUTH);
        stages.add(payment, PAYMENT);

        var issuedScroll = new JScrollPane(issuedDetails);
        issuedScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        stages.add(issuedScroll, ISSUED);
        add(stages, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    public void onReserve(BiConsumer<List<PassengerRequest>, List<VehicleRequest>> action) {
        reserve.addActionListener(event -> {
            if (!finishEditing(passengerTable) || !finishEditing(vehicleTable)) {
                showMessage("Ολοκλήρωσε την επεξεργασία των στοιχείων.");
                return;
            }
            var people = new ArrayList<PassengerRequest>();
            var cars = new ArrayList<VehicleRequest>();
            try {
                for (int i = 0; i < passengers.getRowCount(); i++) {
                    people.add(new PassengerRequest(cellText(passengers, i, 0),
                            LocalDate.parse(cellText(passengers, i, 1), DATE),
                            (PassengerCategory) passengers.getValueAt(i, 2),
                            (SeatCategory) passengers.getValueAt(i, 3), null, null));
                }
            } catch (IllegalArgumentException | DateTimeParseException invalid) {
                showMessage("Συμπλήρωσε όνομα και έγκυρη ημερομηνία γέννησης για κάθε επιβάτη.");
                return;
            }
            try {
                for (int i = 0; i < vehicles.getRowCount(); i++) {
                    int driver = Integer.parseInt(cellText(vehicles, i, 2));
                    if (driver < 1 || driver > people.size()) {
                        throw new IllegalArgumentException("Invalid driver row");
                    }
                    cars.add(new VehicleRequest((VehicleCategory) vehicles.getValueAt(i, 0),
                            cellText(vehicles, i, 1), driver - 1));
                }
            } catch (IllegalArgumentException invalid) {
                showMessage("Συμπλήρωσε πινακίδα και αριθμό επιβάτη-οδηγού για κάθε όχημα.");
                return;
            }
            action.accept(people, cars);
        });
    }

    public void onPay(Consumer<PaymentMethodType> action) {
        pay.addActionListener(event -> action.accept(method.getSelectedIndex() == 0
                ? PaymentMethodType.CARD : PaymentMethodType.IRIS));
    }

    public void onBack(Runnable action) {
        back.addActionListener(event -> action.run());
    }

    public void open(TripSearchPanel.Selection selection) {
        finishEditing(passengerTable);
        finishEditing(vehicleTable);
        passengers.setRowCount(0);
        passengers.addRow(new Object[] {"Δοκιμή Επιβάτη", "01/01/1990", PassengerCategory.ADULT, SeatCategory.DECK});
        vehicles.setRowCount(0);
        method.setSelectedIndex(0);
        trip.setText(selection.tripCode() + " · " + selection.origin() + " → " + selection.destination()
                + " · " + DATE.format(selection.departureDate()));
        showForm(" ");
    }

    public void showForm(String message) {
        paymentAvailable = false;
        layout.show(stages, FORM);
        showMessage(message);
    }

    public void showQuote(PendingBooking pending) {
        var quote = pending.quote();
        var deadline = pending.hold().expiresAt();
        if (quote.validUntil().isBefore(deadline)) {
            deadline = quote.validUntil();
        }
        var details = new StringBuilder("Κράτηση ").append(pending.bookingCode())
                .append("\nΚλειδωμένη τιμή: ").append(currency(quote.totalAmount()))
                .append("\nΛήξη δέσμευσης: ").append(DEADLINE.format(deadline)).append("\n\n");
        quote.passengers().forEach(person -> details.append(person.fullName()).append(" · ")
                .append(currency(person.finalPrice())).append('\n'));
        quote.vehicles().forEach(vehicle -> details.append(vehicle.licensePlate()).append(" · ")
                .append(currency(vehicle.fare())).append('\n'));
        paymentDetails.setText(details.toString());
        paymentDetails.setCaretPosition(0);
        paymentAvailable = true;
        layout.show(stages, PAYMENT);
        showMessage(" ");
    }

    public void showIssued(BookingConfirmation confirmation) {
        paymentAvailable = false;
        issuedDetails.setText("Τα εισιτήρια εκδόθηκαν.\n\nΚράτηση: " + confirmation.bookingCode()
                + "\nΧρεώθηκε: " + currency(confirmation.totalAmount())
                + "\n\nΑριθμοί εισιτηρίων\n" + String.join("\n", confirmation.ticketNumbers()));
        issuedDetails.setCaretPosition(0);
        layout.show(stages, ISSUED);
        showMessage(" ");
    }

    public void showPaymentUnresolved() {
        paymentAvailable = false;
        showMessage("Η κατάσταση πληρωμής είναι άγνωστη. Μην επαναλάβεις τη χρέωση.");
    }

    public void showAlreadyIssued() {
        paymentAvailable = false;
        showMessage("Τα εισιτήρια αυτής της κράτησης έχουν ήδη εκδοθεί.");
    }

    public void showBusy(String message) {
        status.setText(message);
        setBusy(true);
    }

    public void showMessage(String message) {
        status.setText(message);
        setBusy(false);
    }

    private void setBusy(boolean busy) {
        back.setEnabled(!busy);
        reserve.setEnabled(!busy);
        pay.setEnabled(!busy && paymentAvailable);
        method.setEnabled(!busy && paymentAvailable);
        passengerTable.setEnabled(!busy);
        vehicleTable.setEnabled(!busy);
        rowButtons.forEach(button -> button.setEnabled(!busy));
    }

    private JPanel rows(String title, JTable table, DefaultTableModel model,
            Supplier<Object[]> newRow, int minimumRows, String name) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        var add = new JButton("Προσθήκη");
        add.setName("add" + name);
        add.addActionListener(event -> model.addRow(newRow.get()));
        var remove = new JButton("Αφαίρεση τελευταίου");
        remove.setName("remove" + name);
        remove.addActionListener(event -> {
            if (finishEditing(table) && model.getRowCount() > minimumRows) {
                model.removeRow(model.getRowCount() - 1);
            }
        });
        rowButtons.add(add);
        rowButtons.add(remove);
        var section = UiTheme.surfaceCard();
        section.setLayout(new BorderLayout(0, 8));
        section.add(UiTheme.sectionLabel(title), BorderLayout.NORTH);
        var scroll = new JScrollPane(table);
        scroll.getViewport().setBackground(UiTheme.SURFACE);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        section.add(scroll, BorderLayout.CENTER);
        section.add(actions(add, remove), BorderLayout.SOUTH);
        return section;
    }

    private static JPanel actions(Component... components) {
        var panel = new JPanel();
        panel.setOpaque(false);
        for (Component component : components) {
            panel.add(component);
        }
        return panel;
    }

    private static void choices(JTable table, int column, Object[] options) {
        var choices = new JComboBox<>(options);
        choices.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list,
                        value == null ? "" : LABELS.get(value), index, selected, focus);
            }
        });
        var tableColumn = table.getColumnModel().getColumn(column);
        tableColumn.setCellEditor(new DefaultCellEditor(choices));
        tableColumn.setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                super.setValue(value == null ? "" : LABELS.get(value));
            }
        });
    }

    private static boolean finishEditing(JTable table) {
        return !table.isEditing() || table.getCellEditor().stopCellEditing();
    }

    private static String cellText(DefaultTableModel model, int row, int column) {
        return java.util.Objects.toString(model.getValueAt(row, column), "").strip();
    }

    private static JTextArea summaryArea() {
        var area = new JTextArea();
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setMargin(new Insets(8, 8, 8, 8));
        return area;
    }

    private static String currency(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("el-GR")).format(amount);
    }
}
