package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.service.ReportingService.AgencyLedgerRow;
import gr.tuc.tuclines.service.ReportingService.PaymentSummaryRow;
import gr.tuc.tuclines.service.ReportingService.ReportBundle;
import gr.tuc.tuclines.service.ReportingService.TripReportRow;

/** Αναφορές διοίκησης και χειροκίνητη διεκπεραίωση εκκρεμών κλήσεων (FR-41, FR-43). */
public final class AdminOperationsPanel extends JPanel {

    private final JTabbedPane tabs = new JTabbedPane();
    private final DefaultTableModel tripsModel = nonEditableModel(
            "Δρομολόγιο", "Γραμμή", "Αναχώρηση", "Κατάσταση", "Εισιτήρια", "Χωρητικότητα", "Πληρότητα %", "Έσοδα");
    private final DefaultTableModel paymentsModel = nonEditableModel(
            "Πάροχος / Κανάλι", "Χρεώσεις", "Επιστροφές", "Καθαρό", "Αβέβαιες");
    private final DefaultTableModel agenciesModel = nonEditableModel(
            "Πρακτορείο", "Επωνυμία", "Προμήθεια %", "Όριο", "Οφειλή", "Διαθέσιμο", "Κρατήσεις");
    private final DefaultTableModel callsModel = nonEditableModel(
            "Κωδικός", "Υπηρεσία", "Λειτουργία", "Φορτίο", "Προσπάθειες", "Τελευταία", "Κατάσταση");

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
        var tables = new JPanel(new GridLayout(3, 1, 0, 10));
        tables.setOpaque(false);
        tables.add(section("Πωλήσεις και πληρότητα δρομολογίων", tripsTable));
        tables.add(section("Πληρωμές και επιστροφές", paymentsTable));
        tables.add(section("Καρτέλες πρακτορείων", agenciesTable));

        var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        footer.add(refreshReportsButton);

        var panel = new JPanel(new BorderLayout(0, 8));
        panel.setOpaque(false);
        panel.add(tables, BorderLayout.CENTER);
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

    private static JPanel section(String title, JTable table) {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 6));
        card.add(UiTheme.sectionLabel(title), BorderLayout.NORTH);
        card.add(UiTheme.styleScrollPane(new JScrollPane(table)), BorderLayout.CENTER);
        return card;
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
            tripsModel.addRow(new Object[] {r.tripCode(), r.routeCode(), r.departure(), r.status(),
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
        callsModel.setRowCount(0);
        for (PendingServiceCall call : calls) {
            callsModel.addRow(new Object[] {call.getCallId(), call.getTargetService().name(),
                    call.getOperationType(), call.getPayload(), call.getRetryCount(),
                    call.getLastAttemptAt() == null ? "—" : UiTheme.formatDateTime(call.getLastAttemptAt()),
                    call.getStatus().name()});
        }
        if (callsModel.getRowCount() > 0 && callsTable.getSelectedRow() < 0) {
            callsTable.setRowSelectionInterval(0, 0);
        }
        updateButtons();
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
