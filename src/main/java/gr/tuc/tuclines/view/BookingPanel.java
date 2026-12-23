package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.AbstractCellEditor;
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
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellEditor;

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
    private static final DateTimeFormatter DEADLINE = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm:ss");
    private static final Map<PassengerCategory, String> PASSENGER_LABELS = Map.of(
            PassengerCategory.ADULT, "Ενήλικας",
            PassengerCategory.INFANT, "Βρέφος",
            PassengerCategory.CHILD, "Παιδί",
            PassengerCategory.STUDENT, "Φοιτητής",
            PassengerCategory.ISLAND_RESIDENT, "Νησιώτης",
            PassengerCategory.LARGE_FAMILY, "Πολύτεκνος",
            PassengerCategory.DISABLED, "ΑμεΑ",
            PassengerCategory.DISABLED_COMPANION, "Συνοδός ΑμεΑ");

    private final CardLayout layout = new CardLayout();
    private final JPanel stages = new JPanel(layout);
    private final JLabel trip = new JLabel();
    private final JLabel status = new JLabel(" ");
    private final JLabel stepForm = new JLabel("1. Στοιχεία επιβατών");
    private final JLabel stepPayment = new JLabel("2. Κλειδωμένη τιμή & πληρωμή");
    private final JLabel stepIssued = new JLabel("3. Έκδοση εισιτηρίων");
    private final JButton back = UiTheme.secondaryButton("Αποτελέσματα αναζήτησης");
    private final JButton reserve = UiTheme.primaryButton("Δέσμευση θέσεων");
    private final JButton pay = UiTheme.primaryButton("Πληρωμή και έκδοση");
    private final JButton reconcile = UiTheme.secondaryButton("Έλεγχος συναλλαγής");
    private final JButton newSearchAfterIssue = UiTheme.secondaryButton("Νέα αναζήτηση");
    private final JButton viewMyBookingsAfterIssue = UiTheme.primaryButton("Οι κρατήσεις μου");
    private final JComboBox<String> method = UiTheme.styleComboBox(new JComboBox<>(new String[] {"Κάρτα", "IRIS"}));
    private final JTextArea paymentDetails = summaryArea();
    private final JTextArea issuedDetails = summaryArea();
    private final JTextField promoCode = UiTheme.styleCompactTextField(new JTextField(12));
    private final DefaultTableModel passengers = new DefaultTableModel(
            new String[] {"Ονοματεπώνυμο", "Γέννηση (ΗΗ/ΜΜ/ΕΕΕΕ)", "Κατηγορία", "Θέση",
                    "Ταυτότητα / διαβατήριο", "Αρ. δικαιολογητικού", "Ειδικές ανάγκες"}, 0);
    private final DefaultTableModel vehicles = new DefaultTableModel(
            new String[] {"Κατηγορία", "Πινακίδα", "Αριθμός επιβάτη-οδηγού"}, 0);
    private final JTable passengerTable = new JTable(passengers);
    private final JTable vehicleTable = new JTable(vehicles);
    private final List<JButton> rowButtons = new ArrayList<>();
    private Runnable backAction = () -> { };
    private Runnable openMyBookingsAction = () -> { };
    private boolean paymentAvailable;
    private SeatCategory defaultSeatCategory = SeatCategory.DECK;

    public BookingPanel() {
        super(new BorderLayout(0, 12));
        setName("bookingPanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(14, 20, 18, 20));
        trip.setName("bookingTrip");
        trip.setFont(trip.getFont().deriveFont(Font.BOLD, 16f));
        trip.setForeground(UiTheme.TEXT);
        status.setName("bookingStatus");
        status.setForeground(UiTheme.TEXT_SECONDARY);
        back.setName("returnToResults");
        reserve.setName("reserveBooking");
        pay.setName("confirmBooking");
        reconcile.setName("reconcilePayment");
        reconcile.setVisible(false);
        newSearchAfterIssue.setName("newSearchAfterIssue");
        viewMyBookingsAfterIssue.setName("viewMyBookingsAfterIssue");
        method.setName("paymentMethod");
        paymentDetails.setName("lockedQuote");
        issuedDetails.setName("issuedTickets");
        passengerTable.setName("bookingPassengers");
        promoCode.setName("bookingPromoCode");
        vehicleTable.setName("bookingVehicles");
        UiTheme.styleTable(passengerTable);
        UiTheme.styleTable(vehicleTable);

        passengerTable.getColumnModel().getColumn(0).setCellEditor(textCellEditor());
        passengerTable.getColumnModel().getColumn(1).setCellEditor(new DatePickerCellEditor(passengerTable));
        choices(passengerTable, 2, PassengerCategory.values());
        choices(passengerTable, 3, SeatCategory.values());
        passengerTable.getColumnModel().getColumn(4).setCellEditor(textCellEditor());
        passengerTable.getColumnModel().getColumn(5).setCellEditor(textCellEditor());
        passengerTable.getColumnModel().getColumn(6).setCellEditor(textCellEditor());
        passengerTable.getColumnModel().getColumn(6).setPreferredWidth(200);
        passengerTable.getColumnModel().getColumn(0).setPreferredWidth(220);
        passengerTable.getColumnModel().getColumn(1).setPreferredWidth(180);
        passengerTable.getColumnModel().getColumn(2).setPreferredWidth(150);
        passengerTable.getColumnModel().getColumn(3).setPreferredWidth(160);
        passengerTable.getColumnModel().getColumn(4).setPreferredWidth(160);
        passengerTable.getColumnModel().getColumn(5).setPreferredWidth(160);

        choices(vehicleTable, 0, VehicleCategory.values());
        vehicleTable.getColumnModel().getColumn(1).setCellEditor(textCellEditor());
        vehicleTable.getColumnModel().getColumn(2).setCellEditor(textCellEditor());
        vehicleTable.getColumnModel().getColumn(0).setPreferredWidth(160);
        vehicleTable.getColumnModel().getColumn(1).setPreferredWidth(160);
        vehicleTable.getColumnModel().getColumn(2).setPreferredWidth(200);

        var topBar = new JPanel(new BorderLayout(12, 0));
        topBar.setOpaque(false);
        topBar.add(back, BorderLayout.WEST);
        topBar.add(trip, BorderLayout.CENTER);

        var stepsBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 16, 4));
        stepsBar.setBackground(UiTheme.PANEL_BG);
        stepsBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)));
        stepsBar.add(stepForm);
        stepsBar.add(UiTheme.hintLabel("→"));
        stepsBar.add(stepPayment);
        stepsBar.add(UiTheme.hintLabel("→"));
        stepsBar.add(stepIssued);

        var header = new JPanel(new BorderLayout(0, 10));
        header.setOpaque(false);
        header.add(topBar, BorderLayout.NORTH);
        header.add(stepsBar, BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        stages.setOpaque(false);
        var form = new JPanel(new BorderLayout(0, 10));
        form.setOpaque(false);
        var lists = new JPanel(new GridLayout(2, 1, 0, 10));
        lists.setOpaque(false);
        lists.add(rows("Επιβάτες", passengerTable, passengers,
                () -> new Object[] {"", "", PassengerCategory.ADULT, defaultSeatCategory, "", "", ""}, 1, "Passenger"));
        lists.add(rows("Οχήματα (προαιρετικά)", vehicleTable, vehicles,
                () -> new Object[] {VehicleCategory.CAR, "", 1}, 0, "Vehicle"));
        form.add(lists, BorderLayout.CENTER);
        var promoLabel = UiTheme.hintLabel("Κωδικός προσφοράς");
        promoLabel.setLabelFor(promoCode);
        form.add(actions(promoLabel, promoCode, reserve), BorderLayout.SOUTH);
        stages.add(form, FORM);

        var payment = UiTheme.cardPanel();
        payment.setLayout(new BorderLayout(0, 12));
        payment.add(UiTheme.sectionLabel("Κλειδωμένη προσφορά"), BorderLayout.NORTH);
        var paymentScroll = UiTheme.styleScrollPane(new JScrollPane(paymentDetails));
        payment.add(paymentScroll, BorderLayout.CENTER);
        var methodLabel = UiTheme.hintLabel("Δοκιμαστικός τρόπος πληρωμής");
        methodLabel.setLabelFor(method);
        payment.add(actions(methodLabel, method, pay, reconcile), BorderLayout.SOUTH);
        stages.add(payment, PAYMENT);

        var issuedCard = UiTheme.cardPanel();
        issuedCard.setLayout(new BorderLayout(0, 12));
        var issuedHeading = UiTheme.sectionLabel("Η κράτηση ολοκληρώθηκε");
        issuedHeading.setForeground(UiTheme.SUCCESS);
        issuedCard.add(issuedHeading, BorderLayout.NORTH);
        issuedCard.add(UiTheme.styleScrollPane(new JScrollPane(issuedDetails)), BorderLayout.CENTER);
        back.addActionListener(event -> backAction.run());
        newSearchAfterIssue.addActionListener(event -> backAction.run());
        viewMyBookingsAfterIssue.addActionListener(event -> openMyBookingsAction.run());
        issuedCard.add(actions(newSearchAfterIssue, viewMyBookingsAfterIssue), BorderLayout.SOUTH);
        stages.add(issuedCard, ISSUED);

        add(stages, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setActiveStep(FORM);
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
                    String name = cellText(passengers, i, 0);
                    LocalDate birth = LocalDate.parse(cellText(passengers, i, 1), DatePickerField.DATE_FORMAT);
                    String id = cellText(passengers, i, 4);
                    if (id.isBlank()) {
                        showMessage("Συμπλήρωσε ταυτότητα ή διαβατήριο για κάθε επιβάτη.");
                        return;
                    }
                    var category = (PassengerCategory) passengers.getValueAt(i, 2);
                    String proof = cellText(passengers, i, 5);
                    if (category.requiresDiscountDocument() && proof.isBlank()) {
                        showMessage("Συμπλήρωσε αριθμό δικαιολογητικού για τους επιβάτες με έκπτωση.");
                        return;
                    }
                    String needs = cellText(passengers, i, 6);
                    people.add(new PassengerRequest(name, birth, category,
                            (SeatCategory) passengers.getValueAt(i, 3), proof,
                            needs.isBlank() ? null : needs, id));
                }
            } catch (IllegalArgumentException | DateTimeParseException invalid) {
                showMessage("Συμπλήρωσε όνομα και έγκυρη ημερομηνία γέννησης (ΗΗ/ΜΜ/ΕΕΕΕ) για κάθε επιβάτη.");
                return;
            }
            try {
                for (int i = 0; i < vehicles.getRowCount(); i++) {
                    String plate = cellText(vehicles, i, 1);
                    if (plate.isBlank()) {
                        showMessage("Συμπλήρωσε πινακίδα για κάθε όχημα.");
                        return;
                    }
                    int driver = Integer.parseInt(cellText(vehicles, i, 2));
                    if (driver < 1 || driver > people.size()) {
                        throw new IllegalArgumentException("Invalid driver row");
                    }
                    cars.add(new VehicleRequest((VehicleCategory) vehicles.getValueAt(i, 0),
                            plate, driver - 1));
                }
            } catch (IllegalArgumentException invalid) {
                showMessage("Συμπλήρωσε πινακίδα και αριθμό επιβάτη-οδηγού για κάθε όχημα.");
                return;
            }
            action.accept(people, cars);
        });
    }

    public String promoCode() {
        String code = promoCode.getText().strip();
        return code.isEmpty() ? null : code;
    }

    public void onPay(Consumer<PaymentMethodType> action) {
        pay.addActionListener(event -> action.accept(method.getSelectedIndex() == 0
                ? PaymentMethodType.CARD : PaymentMethodType.IRIS));
    }

    public void onReconcile(Runnable action) {
        reconcile.addActionListener(event -> action.run());
    }

    public void onBack(Runnable action) {
        this.backAction = action;
    }

    public void onOpenMyBookings(Runnable action) {
        this.openMyBookingsAction = action;
    }

    public void setDefaultSeatCategory(SeatCategory category) {
        this.defaultSeatCategory = category != null ? category : SeatCategory.DECK;
    }

    public void open(TripSearchPanel.Selection selection) {
        clearForResume();
        trip.setText(selection.tripCode() + " · " + selection.origin() + " → " + selection.destination()
                + " · " + DatePickerField.DATE_FORMAT.format(selection.departureDate()));
    }

    public void clearForResume() {
        finishEditing(passengerTable);
        finishEditing(vehicleTable);
        passengers.setRowCount(0);
        passengers.addRow(new Object[] {"", "", PassengerCategory.ADULT, defaultSeatCategory, "", "", ""});
        promoCode.setText("");
        vehicles.setRowCount(0);
        method.setSelectedIndex(0);
        trip.setText(" ");
        paymentDetails.setText("");
        issuedDetails.setText("");
        showForm(" ");
    }

    public void showForm(String message) {
        paymentAvailable = false;
        setActiveStep(FORM);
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
                .append("\nΚλειδωμένη τιμή: ").append(UiTheme.formatCurrency(quote.totalAmount()))
                .append("\nΝαύλοι: ").append(UiTheme.formatCurrency(quote.fareTotal()))
                .append("\nΕκπτώσεις: ").append(UiTheme.formatCurrency(quote.discountTotal()))
                .append("\nΛιμενικά τέλη: ").append(UiTheme.formatCurrency(quote.portFeeTotal()))
                .append("\nΤέλος υπηρεσίας: ").append(UiTheme.formatCurrency(quote.serviceFeeTotal()))
                .append("\nΛήξη δέσμευσης: ").append(DEADLINE.format(deadline)).append("\n\n");
        quote.passengers().forEach(person -> details.append(person.fullName()).append(" · ")
                .append(UiTheme.formatCurrency(person.finalPrice())).append('\n'));
        quote.vehicles().forEach(vehicle -> details.append(vehicle.licensePlate()).append(" · ")
                .append(UiTheme.formatCurrency(vehicle.fare())).append('\n'));
        paymentDetails.setText(details.toString());
        paymentDetails.setCaretPosition(0);
        paymentAvailable = true;
        reconcile.setVisible(false);
        setActiveStep(PAYMENT);
        layout.show(stages, PAYMENT);
        showMessage(" ");
    }

    public void showIssued(BookingConfirmation confirmation) {
        paymentAvailable = false;
        var issued = new StringBuilder("Τα εισιτήρια εκδόθηκαν.\n\nΚράτηση: ")
                .append(confirmation.bookingCode())
                .append("\nΧρεώθηκε: ").append(UiTheme.formatCurrency(confirmation.totalAmount()))
                .append("\n\nΑριθμοί εισιτηρίων\n")
                .append(String.join("\n", confirmation.ticketNumbers()));
        var needsNotes = new ArrayList<String>();
        for (int i = 0; i < passengers.getRowCount(); i++) {
            String needs = cellText(passengers, i, 6);
            if (!needs.isBlank()) {
                String who = cellText(passengers, i, 0);
                needsNotes.add((who.isBlank() ? "Επιβάτης " + (i + 1) : who) + ": " + needs);
            }
        }
        if (!needsNotes.isEmpty()) {
            issued.append("\n\nΕιδικές ανάγκες\n").append(String.join("\n", needsNotes));
        }
        issuedDetails.setText(issued.toString());
        issuedDetails.setCaretPosition(0);
        setActiveStep(ISSUED);
        layout.show(stages, ISSUED);
        showMessage(" ");
    }

    public void showPaymentUnresolved() {
        paymentAvailable = false;
        if (paymentDetails.getText().isBlank()) {
            paymentDetails.setText("Κράτηση σε εκκρεμή έλεγχο συναλλαγής.\n"
                    + "Πάτησε «Έλεγχος συναλλαγής» για επαλήθευση με τον πάροχο.");
        }
        reconcile.setVisible(true);
        setActiveStep(PAYMENT);
        layout.show(stages, PAYMENT);
        showMessage("Η κατάσταση πληρωμής είναι άγνωστη. Πάτησε «Έλεγχος συναλλαγής» πριν ξαναπροσπαθήσεις.");
    }

    public void showReconciledForRetry() {
        paymentAvailable = true;
        reconcile.setVisible(false);
        showMessage("Δεν έγινε χρέωση. Μπορείς να δοκιμάσεις ξανά την πληρωμή.");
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
        reconcile.setEnabled(!busy && reconcile.isVisible());
        method.setEnabled(!busy && paymentAvailable);
        promoCode.setEnabled(!busy);
        passengerTable.setEnabled(!busy);
        vehicleTable.setEnabled(!busy);
        rowButtons.forEach(button -> button.setEnabled(!busy));
    }

    private JPanel rows(String title, JTable table, DefaultTableModel model,
            Supplier<Object[]> newRow, int minimumRows, String name) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        var add = UiTheme.secondaryButton("Προσθήκη");
        add.setName("add" + name);
        add.addActionListener(event -> model.addRow(newRow.get()));
        var remove = UiTheme.secondaryButton("Αφαίρεση τελευταίου");
        remove.setName("remove" + name);
        remove.addActionListener(event -> {
            if (finishEditing(table) && model.getRowCount() > minimumRows) {
                model.removeRow(model.getRowCount() - 1);
            }
        });
        rowButtons.add(add);
        rowButtons.add(remove);
        var section = UiTheme.cardPanel();
        section.setLayout(new BorderLayout(0, 8));
        section.add(UiTheme.sectionLabel(title), BorderLayout.NORTH);
        var scroll = UiTheme.styleScrollPane(new JScrollPane(table));
        section.add(scroll, BorderLayout.CENTER);
        section.add(actions(add, remove), BorderLayout.SOUTH);
        return section;
    }

    private void setActiveStep(String activeStage) {
        styleStepLabel(stepForm, FORM.equals(activeStage));
        styleStepLabel(stepPayment, PAYMENT.equals(activeStage));
        styleStepLabel(stepIssued, ISSUED.equals(activeStage));
    }

    private static void styleStepLabel(JLabel label, boolean active) {
        label.setForeground(active ? UiTheme.PRIMARY : UiTheme.TEXT_SECONDARY);
        label.setFont(label.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN, 12.5f));
    }

    private static DefaultCellEditor textCellEditor() {
        var editor = new DefaultCellEditor(UiTheme.styleCompactTextField(new JTextField()));
        editor.setClickCountToStart(1);
        return editor;
    }

    private static final class DatePickerCellEditor extends AbstractCellEditor implements TableCellEditor {
        private final JTable owner;
        private final DatePickerField picker = new DatePickerField(LocalDate.of(1990, 1, 1), true);

        DatePickerCellEditor(JTable owner) {
            this.owner = owner;
            int maxYear = Math.max(gr.tuc.tuclines.simulation.SystemClock.getInstance().now().getYear(),
                    gr.tuc.tuclines.AppContext.DEMO_TO.getYear());
            picker.setYearRange(1920, maxYear);
            picker.addActionListener(event -> {
                if (owner.isEditing() && owner.getCellEditor() == this) {
                    stopCellEditing();
                }
            });
            picker.addDatePickedListener(() -> SwingUtilities.invokeLater(() -> {
                if (owner.isEditing() && owner.getCellEditor() == DatePickerCellEditor.this) {
                    stopCellEditing();
                }
            }));
            picker.addPopupVisibilityListener(
                    open -> owner.putClientProperty("terminateEditOnFocusLost", !open));
        }

        @Override
        public Object getCellEditorValue() {
            return picker.getText();
        }

        @Override
        public Component getTableCellEditorComponent(JTable table, Object value,
                boolean isSelected, int row, int column) {
            picker.setText(value == null ? "" : value.toString());
            return picker;
        }

        @Override
        public boolean stopCellEditing() {
            picker.closePopup();
            owner.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
            return super.stopCellEditing();
        }

        @Override
        public void cancelCellEditing() {
            picker.closePopup();
            owner.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
            super.cancelCellEditing();
        }
    }

    private static JPanel actions(Component... components) {
        var panel = new JPanel();
        panel.setOpaque(false);
        for (Component component : components) {
            panel.add(component);
        }
        return panel;
    }

    private static String optionLabel(Object value) {
        if (value instanceof PassengerCategory passenger) {
            return PASSENGER_LABELS.getOrDefault(passenger, "");
        }
        if (value instanceof SeatCategory seat) {
            return UiTheme.seatCategoryLabel(seat);
        }
        if (value instanceof VehicleCategory vehicle) {
            return UiTheme.vehicleCategoryLabel(vehicle);
        }
        return "";
    }

    private static void choices(JTable table, int column, Object[] options) {
        var choices = new JComboBox<>(options);
        choices.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list,
                        optionLabel(value), index, selected, focus);
            }
        });
        var tableColumn = table.getColumnModel().getColumn(column);
        var editor = new DefaultCellEditor(choices);
        editor.setClickCountToStart(1);
        tableColumn.setCellEditor(editor);
        tableColumn.setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object value) {
                super.setValue(optionLabel(value));
                setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            }
        });
    }

    private static boolean finishEditing(JTable table) {
        return !table.isEditing() || table.getCellEditor().stopCellEditing();
    }

    private static String cellText(DefaultTableModel model, int row, int column) {
        return Objects.toString(model.getValueAt(row, column), "").strip();
    }

    private static JTextArea summaryArea() {
        var area = UiTheme.styleTextArea(new JTextArea());
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }
}
