package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.NotificationQueryService.NotificationView;

/** Οθόνη ιστορικού ειδοποιήσεων συνδεδεμένου πελάτη (UC-09). */
public final class NotificationsPanel extends JPanel {

    private final JLabel countLabel = UiTheme.hintLabel(" ");
    private final JLabel statusLabel = new JLabel(" ");
    private final JButton refreshButton = UiTheme.secondaryButton("Ανανέωση");
    private final JButton backHomeButton = UiTheme.secondaryButton("Αρχική");

    private final DefaultTableModel model = new DefaultTableModel(
            new String[] {"Ημερομηνία", "Κανάλι", "Δρομολόγιο", "Κατάσταση", "Μήνυμα"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final JTextArea detailArea = UiTheme.styleTextArea(new JTextArea(4, 40));

    private List<NotificationView> displayed = List.of();
    private boolean busy;
    private Runnable refreshAction = () -> { };
    private Runnable backHomeAction = () -> { };

    public NotificationsPanel() {
        super(new BorderLayout(0, 12));
        setName("notificationsPanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(14, 20, 18, 20));

        countLabel.setName("notificationsCount");
        statusLabel.setName("notificationsStatus");
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        refreshButton.setName("notificationsRefresh");
        backHomeButton.setName("notificationsBackHome");

        table.setName("notificationsTable");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(135);
        table.getColumnModel().getColumn(1).setPreferredWidth(120);
        table.getColumnModel().getColumn(2).setPreferredWidth(95);
        table.getColumnModel().getColumn(3).setPreferredWidth(95);
        table.getColumnModel().getColumn(4).setPreferredWidth(360);

        detailArea.setName("notificationDetail");
        detailArea.setEditable(false);
        detailArea.setLineWrap(true);
        detailArea.setWrapStyleWord(true);
        detailArea.setText("Επιλέξτε ειδοποίηση για πλήρη προβολή του μηνύματος.");

        refreshButton.addActionListener(e -> {
            if (!busy) {
                refreshAction.run();
            }
        });
        backHomeButton.addActionListener(e -> {
            if (!busy) {
                backHomeAction.run();
            }
        });
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateSelectedDetail();
            }
        });

        add(buildHeader(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);
    }

    private JPanel buildHeader() {
        var top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);

        var left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiTheme.titleLabel("Ιστορικό Ειδοποιήσεων"));
        left.add(Box.createVerticalStrut(2));
        left.add(countLabel);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        actions.add(backHomeButton);

        var bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.add(left, BorderLayout.WEST);
        bar.add(actions, BorderLayout.EAST);

        top.add(bar, BorderLayout.NORTH);
        top.add(statusLabel, BorderLayout.SOUTH);
        return top;
    }

    private JPanel buildBody() {
        var body = new JPanel(new BorderLayout(0, 12));
        body.setOpaque(false);

        var tableCard = UiTheme.cardPanel();
        tableCard.setLayout(new BorderLayout());
        tableCard.add(UiTheme.styleScrollPane(new JScrollPane(table)), BorderLayout.CENTER);

        var detailCard = UiTheme.cardPanel();
        detailCard.setLayout(new BorderLayout(0, 8));
        detailCard.add(UiTheme.sectionLabel("Λεπτομέρειες ειδοποίησης"), BorderLayout.NORTH);
        var detailScroll = UiTheme.styleScrollPane(new JScrollPane(detailArea));
        detailScroll.setPreferredSize(new Dimension(500, 110));
        detailCard.add(detailScroll, BorderLayout.CENTER);

        body.add(tableCard, BorderLayout.CENTER);
        body.add(detailCard, BorderLayout.SOUTH);
        return body;
    }

    private void updateSelectedDetail() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= displayed.size()) {
            detailArea.setText(displayed.isEmpty()
                    ? "Δεν υπάρχουν ειδοποιήσεις για τον λογαριασμό σας."
                    : "Επιλέξτε ειδοποίηση για πλήρη προβολή του μηνύματος.");
            detailArea.setCaretPosition(0);
            return;
        }
        NotificationView item = displayed.get(row);
        String sentText = item.sentAt() == null ? "—" : UiTheme.formatDateTime(item.sentAt());
        String tripText = item.tripCode() == null || item.tripCode().isBlank() ? "Γενική" : item.tripCode();
        detailArea.setText("Ημερομηνία: " + sentText
                + " · Κανάλι: " + UiTheme.channelLabel(item.channel())
                + " · Δρομολόγιο: " + tripText
                + " · Κατάσταση: " + UiTheme.notificationStatusLabel(item.status())
                + "\n\n" + (item.message() == null ? "" : item.message()));
        detailArea.setCaretPosition(0);
    }

    public void onRefresh(Runnable action) {
        this.refreshAction = action == null ? () -> { } : action;
    }

    public void onBackHome(Runnable action) {
        this.backHomeAction = action == null ? () -> { } : action;
    }

    public void showLoading(String message) {
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setText(message == null ? "Φόρτωση…" : message);
    }

    public void showNotifications(List<NotificationView> items) {
        displayed = items == null ? List.of() : List.copyOf(items);
        model.setRowCount(0);
        for (NotificationView item : displayed) {
            model.addRow(new Object[] {
                    item.sentAt() == null ? "—" : UiTheme.formatDateTime(item.sentAt()),
                    UiTheme.channelLabel(item.channel()),
                    item.tripCode() == null || item.tripCode().isBlank() ? "—" : item.tripCode(),
                    UiTheme.notificationStatusLabel(item.status()),
                    item.message() == null ? "" : item.message()
            });
        }
        if (displayed.isEmpty()) {
            countLabel.setText("0 ειδοποιήσεις");
            statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
            statusLabel.setText("Δεν υπάρχουν ειδοποιήσεις για τον λογαριασμό σας.");
            detailArea.setText("Δεν υπάρχουν ειδοποιήσεις για τον λογαριασμό σας.");
        } else {
            countLabel.setText(displayed.size() == 1 ? "1 ειδοποίηση" : displayed.size() + " ειδοποιήσεις");
            statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
            statusLabel.setText(" ");
            table.setRowSelectionInterval(0, 0);
            updateSelectedDetail();
        }
    }

    public void clear() {
        displayed = List.of();
        model.setRowCount(0);
        countLabel.setText(" ");
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setText(" ");
        detailArea.setText("Επιλέξτε ειδοποίηση για πλήρη προβολή του μηνύματος.");
        detailArea.setCaretPosition(0);
    }

    public void showError(String message) {
        statusLabel.setForeground(UiTheme.DANGER);
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        refreshButton.setEnabled(!busy);
        backHomeButton.setEnabled(!busy);
        table.setEnabled(!busy);
    }
}
