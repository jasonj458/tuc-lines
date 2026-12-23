package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.service.ReportingService.AgencyLedgerRow;
import gr.tuc.tuclines.service.ReportingService.Filter;
import gr.tuc.tuclines.service.ReportingService.PaymentSummaryRow;
import gr.tuc.tuclines.service.ReportingService.ReportBundle;
import gr.tuc.tuclines.service.ReportingService.TripReportRow;

/** Αναφορές διοίκησης και χειροκίνητη διεκπεραίωση εκκρεμών κλήσεων (FR-41, FR-43). */
public final class AdminOperationsPanel extends JPanel {

    private final JTabbedPane tabs = new JTabbedPane();
    private final JTabbedPane reportTables = new JTabbedPane();
    private final JTextField from = new JTextField(10);
    private final JTextField to = new JTextField(10);
    private final JTextField tripCode = new JTextField(12);
    private final JButton approveDepartureButton = UiTheme.secondaryButton("Έγκριση αναχώρησης");
    private Consumer<String> approveDepartureAction;
    private final JButton cancelTripButton = UiTheme.dangerButton("Ακύρωση δρομολογίου");
    private BiConsumer<String, String> cancelTripAction;
    private final JButton exportButton = UiTheme.secondaryButton("Εξαγωγή CSV");
    private Consumer<ReportExport> exportAction = export -> { };
    private boolean reportsLoaded;

    public record ReportExport(Path path, List<List<String>> rows, boolean replace) { }
    private final DefaultTableModel tripsModel = nonEditableModel(
            "Δρομολόγιο", "Γραμμή", "Αναχώρηση", "Κατάσταση", "Εισιτήρια", "Χωρητικότητα", "Πληρότητα %", "Έσοδα");
    private final DefaultTableModel paymentsModel = nonEditableModel(
            "Πάροχος / Κανάλι", "Χρεώσεις", "Επιστροφές", "Καθαρό", "Αβέβαιες");
    private final DefaultTableModel agenciesModel = nonEditableModel(
            "Πρακτορείο", "Επωνυμία", "Προμήθεια %", "Όριο", "Οφειλή", "Διαθέσιμο", "Κρατήσεις");
    private final DefaultTableModel callsModel = nonEditableModel(
            "Κωδικός", "Υπηρεσία", "Λειτουργία", "Φορτίο", "Προσπάθειες", "Τελευταία", "Κατάσταση");

    private final JTable ledgerTable = reportTable("reportLedger", "Συναλλαγή", "Χρόνος", "Δρομολόγιο", "Κράτηση",
            "Πάροχος", "Κίνηση", "Ποσό", "Κατάσταση", "Αιτιολογία");
    private final JTable refundsTable = reportTable("reportRefunds", "Αιτιολογία", "Πλήθος", "Ποσό");
    private final JTable promosTable = reportTable("reportPromos", "Κωδικός", "Κρατήσεις");
    private final JTable salesTable = reportTable("reportSales", "Κανάλι", "Κατηγορία", "Εισιτήρια", "Αξία");
    private final JTable walletTable = reportTable("reportWallet", "Πρακτορείο", "Χρόνος", "Κράτηση", "Αναφορά",
            "Κίνηση", "Ποσό", "Οφειλή μετά την κίνηση");
    private final JTable tripsTable = new JTable(tripsModel);
    private final JTable paymentsTable = new JTable(paymentsModel);
    private final JTable agenciesTable = new JTable(agenciesModel);
    private final JTable callsTable = new JTable(callsModel);

    private final JButton refreshReportsButton = UiTheme.secondaryButton("Ανανέωση");
    private final JButton refreshCallsButton = UiTheme.secondaryButton("Ανανέωση");
    private final JButton retryCallButton = UiTheme.primaryButton("Επανάληψη επιλεγμένης");
    private final JButton resolveCallButton = UiTheme.secondaryButton("Διεκπεραιώθηκε χειροκίνητα");
    private final JButton retryNotificationsButton = UiTheme.secondaryButton("Επανάληψη ειδοποιήσεων");
    private final JLabel statusLabel = new JLabel(" ");

    private Runnable refreshAction = () -> { };
    private Consumer<String> retryCallAction = id -> { };
    private Consumer<String> resolveCallAction = id -> { };
    private Runnable retryNotificationsAction = () -> { };
    private boolean busy;

    public AdminOperationsPanel() {
        super(new BorderLayout(0, 10));
        setName("adminOperationsPanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        UiTheme.styleTable(tripsTable);
        UiTheme.styleTable(paymentsTable);
        UiTheme.styleTable(agenciesTable);
        UiTheme.styleTable(callsTable);
        callsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        callsTable.setName("pendingCallsTable");
        tripsTable.setName("reportTripsTable");
        paymentsTable.setName("reportPaymentsTable");
        agenciesTable.setName("reportAgenciesTable");

        from.setName("reportFrom");
        to.setName("reportTo");
        tripCode.setName("reportTripCode");
        exportButton.setName("exportReportCsv");
        approveDepartureButton.setName("approveDeparture");
        approveDepartureButton.setVisible(false);
        cancelTripButton.setName("cancelTrip");
        cancelTripButton.setVisible(false);
        refreshReportsButton.setName("refreshAdminOps");
        refreshCallsButton.setName("refreshPendingCalls");
        retryCallButton.setName("retryPendingCall");
        resolveCallButton.setName("resolvePendingCall");
        retryNotificationsButton.setName("retryNotifications");
        statusLabel.setName("adminOpsStatus");

        tabs.setName("adminOpsTabs");
        tabs.addTab("Αναφορές", buildReportsTab());
        tabs.addTab("Εκκρεμείς κλήσεις", buildCallsTab());

        add(tabs, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);

        refreshReportsButton.addActionListener(e -> refreshAction.run());
        exportButton.addActionListener(e -> exportSelectedReport());
        approveDepartureButton.addActionListener(e -> {
            int row = tripsTable.getSelectedRow();
            if (row >= 0 && approveDepartureAction != null) {
                String code = tripsModel.getValueAt(tripsTable.convertRowIndexToModel(row), 0).toString();
                if (JOptionPane.showConfirmDialog(this, "Να εγκριθεί η αναχώρηση του " + code + ";",
                        "Έγκριση αναχώρησης", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                    approveDepartureAction.accept(code);
                }
            }
        });
        cancelTripButton.addActionListener(e -> {
            int row = tripsTable.getSelectedRow();
            if (row >= 0 && cancelTripAction != null) {
                String code = tripsModel.getValueAt(tripsTable.convertRowIndexToModel(row), 0).toString();
                String reason = JOptionPane.showInputDialog(this, "Αιτιολογία ακύρωσης του " + code
                        + ".\nΗ ακύρωση δεν αναιρείται και όλοι παίρνουν πλήρη επιστροφή.",
                        "Ακύρωση δρομολογίου", JOptionPane.WARNING_MESSAGE);
                if (reason != null) {           // null: ο διαχειριστής πάτησε Άκυρο
                    cancelTripAction.accept(code, reason);
                }
            }
        });
        tripsTable.getSelectionModel().addListSelectionListener(e -> updateButtons());
        reportTables.addChangeListener(e -> updateButtons());
        refreshCallsButton.addActionListener(e -> refreshAction.run());
        retryNotificationsButton.addActionListener(e -> retryNotificationsAction.run());
        retryCallButton.addActionListener(e -> {
            String id = selectedCallId();
            if (id != null) {
                retryCallAction.accept(id);
            }
        });
        resolveCallButton.addActionListener(e -> {
            String id = selectedCallId();
            if (id != null) {
                resolveCallAction.accept(id);
            }
        });
        callsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateButtons();
            }
        });
        updateButtons();
    }

    private JPanel buildReportsTab() {
        reportTables.addTab("Πληρότητα", reportPane(tripsTable));
        reportTables.addTab("Πωλήσεις", reportPane(salesTable));
        reportTables.addTab("Πληρωμές", reportPane(paymentsTable));
        reportTables.addTab("Καθολικό", reportPane(ledgerTable));
        reportTables.addTab("Επιστροφές", reportPane(refundsTable));
        reportTables.addTab("Προσφορές", reportPane(promosTable));
        reportTables.addTab("Πρακτορεία", reportPane(agenciesTable));
        reportTables.addTab("Κινήσεις wallet", reportPane(walletTable));

        var filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        filters.setOpaque(false);
        var fromLabel = new JLabel("Από (ΗΗ/ΜΜ/ΕΕΕΕ)");
        fromLabel.setLabelFor(from);
        filters.add(fromLabel);
        filters.add(from);
        var toLabel = new JLabel("Έως (ΗΗ/ΜΜ/ΕΕΕΕ)");
        toLabel.setLabelFor(to);
        filters.add(toLabel);
        filters.add(to);
        var tripLabel = new JLabel("Κωδικός δρομολογίου");
        tripLabel.setLabelFor(tripCode);
        filters.add(tripLabel);
        filters.add(tripCode);

        var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        footer.add(cancelTripButton);
        footer.add(approveDepartureButton);
        footer.add(exportButton);
        footer.add(refreshReportsButton);

        var panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(filters, BorderLayout.NORTH);
        panel.add(reportTables, BorderLayout.CENTER);
        panel.add(footer, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildCallsTab() {
        var panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(UiTheme.styleScrollPane(new JScrollPane(callsTable)), BorderLayout.CENTER);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(retryNotificationsButton);
        actions.add(resolveCallButton);
        actions.add(retryCallButton);
        actions.add(refreshCallsButton);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private static JScrollPane reportPane(JTable table) {
        return UiTheme.styleScrollPane(new JScrollPane(table));
    }

    private static JTable reportTable(String name, String... columns) {
        JTable table = new JTable(nonEditableModel(columns));
        table.setName(name);
        UiTheme.styleTable(table);
        return table;
    }

    public Filter filter() {
        try {
            return new Filter(parseDate(from), parseDate(to), tripCode.getText());
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Συμπλήρωσε τις ημερομηνίες ως ΗΗ/ΜΜ/ΕΕΕΕ.", invalid);
        }
    }

    private static LocalDate parseDate(JTextField field) {
        String text = field.getText().strip();
        return text.isEmpty() ? null : LocalDate.parse(text, DatePickerField.DATE_FORMAT);
    }

    public void onApproveDeparture(Consumer<String> action) {
        approveDepartureAction = Objects.requireNonNull(action);
        updateButtons();
    }

    public void onCancelTrip(BiConsumer<String, String> action) {
        cancelTripAction = Objects.requireNonNull(action);
        updateButtons();
    }

    public void onExport(Consumer<ReportExport> action) {
        exportAction = Objects.requireNonNull(action);
    }

    private void exportSelectedReport() {
        var chooser = new JFileChooser();
        chooser.setDialogTitle("Εξαγωγή αναφοράς");
        chooser.setSelectedFile(new java.io.File("tuc-lines-report.csv"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path path = chooser.getSelectedFile().toPath();
        boolean replace = Files.exists(path);
        if (replace && JOptionPane.showConfirmDialog(this, "Το αρχείο υπάρχει. Να αντικατασταθεί;",
                "Εξαγωγή αναφοράς", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) {
            return;
        }
        JTable table = (JTable) ((JScrollPane) reportTables.getSelectedComponent()).getViewport().getView();
        List<List<String>> rows = new ArrayList<>();
        List<String> headers = new ArrayList<>();
        for (int col = 0; col < table.getColumnCount(); col++) {
            headers.add(table.getColumnName(col));
        }
        rows.add(headers);
        for (int row = 0; row < table.getRowCount(); row++) {
            List<String> values = new ArrayList<>();
            for (int col = 0; col < table.getColumnCount(); col++) {
                values.add(Objects.toString(table.getValueAt(row, col), ""));
            }
            rows.add(values);
        }
        exportAction.accept(new ReportExport(path, rows, replace));
    }

    public void onRefresh(Runnable action) {
        this.refreshAction = Objects.requireNonNull(action);
    }

    public void onRetryCall(Consumer<String> action) {
        this.retryCallAction = Objects.requireNonNull(action);
    }

    public void onResolveCall(Consumer<String> action) {
        this.resolveCallAction = Objects.requireNonNull(action);
    }

    public void onRetryNotifications(Runnable action) {
        this.retryNotificationsAction = Objects.requireNonNull(action);
    }

    public void showData(ReportBundle reports, List<PendingServiceCall> calls) {
        tripsModel.setRowCount(0);
        for (TripReportRow r : reports.trips()) {
            tripsModel.addRow(new Object[] {r.tripCode(), r.routeCode(),
                    UiTheme.formatDateTimeOrRaw(r.departure()), UiTheme.tripStatusLabel(r.status()),
                    r.issuedTickets(), r.capacity(), r.occupancyPct(), UiTheme.formatCurrency(r.revenue())});
        }
        paymentsModel.setRowCount(0);
        for (PaymentSummaryRow r : reports.payments()) {
            paymentsModel.addRow(new Object[] {r.channel(), UiTheme.formatCurrency(r.charges()),
                    UiTheme.formatCurrency(r.refunds()), UiTheme.formatCurrency(r.net()), r.unresolvedCount()});
        }
        agenciesModel.setRowCount(0);
        for (AgencyLedgerRow r : reports.agencies()) {
            agenciesModel.addRow(new Object[] {r.agencyCode(), r.name(), r.commissionPct(),
                    UiTheme.formatCurrency(r.creditLimit()), UiTheme.formatCurrency(r.currentDebt()),
                    UiTheme.formatCurrency(r.availableCredit()), r.activeBookings()});
        }
        clear(ledgerTable, refundsTable, promosTable, salesTable, walletTable);
        reports.ledger().forEach(row -> add(ledgerTable, row.id(),
                row.time() == null ? "—" : UiTheme.formatDateTime(row.time()),
                row.trip(), row.booking(), row.provider(),
                UiTheme.transactionTypeLabel(row.type()), UiTheme.formatCurrency(row.amount()),
                UiTheme.transactionStatusLabel(row.status()), row.reason()));
        reports.refunds().forEach(row -> add(refundsTable, row.reason(), row.count(),
                UiTheme.formatCurrency(row.amount())));
        reports.promos().forEach(row -> add(promosTable, row.code(), row.bookings()));
        reports.sales().forEach(row -> add(salesTable, row.channel(),
                UiTheme.salesCategoryLabel(row.category()), row.tickets(), UiTheme.formatCurrency(row.amount())));
        reports.wallet().forEach(row -> add(walletTable, row.agency(),
                row.time() == null ? "—" : UiTheme.formatDateTime(row.time()),
                row.booking(), row.reference(), row.operation(),
                UiTheme.formatCurrency(row.amount()), UiTheme.formatCurrency(row.debtAfter())));
        reportsLoaded = true;
        callsModel.setRowCount(0);
        for (PendingServiceCall call : calls) {
            callsModel.addRow(new Object[] {call.getCallId(), UiTheme.externalServiceLabel(call.getTargetService()),
                    call.getOperationType(), call.getPayload(), call.getRetryCount(),
                    call.getLastAttemptAt() == null ? "—" : UiTheme.formatDateTime(call.getLastAttemptAt()),
                    UiTheme.serviceCallStatusLabel(call.getStatus())});
        }
        if (callsModel.getRowCount() > 0 && callsTable.getSelectedRow() < 0) {
            callsTable.setRowSelectionInterval(0, 0);
        }
        if (reports.trips().isEmpty() && reports.ledger().isEmpty()
                && reports.sales().isEmpty() && reports.wallet().isEmpty() && calls.isEmpty()) {
            showStatus("Δεν βρέθηκαν εγγραφές για τα επιλεγμένα φίλτρα.");
        } else {
            showStatus(" ");
        }
        updateButtons();
    }

    private static void clear(JTable... tables) {
        for (JTable table : tables) {
            ((DefaultTableModel) table.getModel()).setRowCount(0);
        }
    }

    private static void add(JTable table, Object... values) {
        ((DefaultTableModel) table.getModel()).addRow(values);
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        updateButtons();
    }

    public void showStatus(String message) {
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
    }

    private String selectedCallId() {
        int row = callsTable.getSelectedRow();
        return row < 0 ? null : Objects.toString(callsModel.getValueAt(callsTable.convertRowIndexToModel(row), 0), null);
    }

    private void updateButtons() {
        boolean hasSelection = callsTable.getSelectedRow() >= 0;
        refreshReportsButton.setEnabled(!busy);
        refreshCallsButton.setEnabled(!busy);
        exportButton.setEnabled(!busy && reportsLoaded);
        approveDepartureButton.setVisible(approveDepartureAction != null && reportTables.getSelectedIndex() == 0);
        approveDepartureButton.setEnabled(!busy && tripsTable.getSelectedRow() >= 0);
        cancelTripButton.setVisible(cancelTripAction != null && reportTables.getSelectedIndex() == 0);
        cancelTripButton.setEnabled(!busy && tripsTable.getSelectedRow() >= 0);
        from.setEnabled(!busy);
        to.setEnabled(!busy);
        tripCode.setEnabled(!busy);
        retryNotificationsButton.setEnabled(!busy);
        retryCallButton.setEnabled(!busy && hasSelection);
        resolveCallButton.setEnabled(!busy && hasSelection);
    }

    private static DefaultTableModel nonEditableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }
}
