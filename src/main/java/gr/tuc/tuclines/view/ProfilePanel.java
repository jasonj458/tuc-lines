package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.AccountService.PaymentMethodView;
import gr.tuc.tuclines.interfaces.AccountService.Profile;
import gr.tuc.tuclines.interfaces.AccountService.ProfileUpdate;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/** Οθόνη προβολής/ενημέρωσης προφίλ και διαχείρισης μεθόδων πληρωμής (UC-02). */
public final class ProfilePanel extends JPanel {

    /** Αποθήκευση μεθόδου πληρωμής από τη φόρμα του προφίλ. */
    @FunctionalInterface
    public interface PaymentMethodAction {
        void save(PaymentMethodType type, String details, boolean makeDefault);
    }

    /** Αλλαγή κωδικού από τη φόρμα του προφίλ. */
    @FunctionalInterface
    public interface PasswordAction {
        void change(String current, String next, String confirmation);
    }

    private final JLabel profileUsername = UiTheme.hintLabel(" ");
    private final JLabel profileStatus = new JLabel(" ");
    private final JButton refreshButton = UiTheme.secondaryButton("Ανανέωση");
    private final JButton backHomeButton = UiTheme.secondaryButton("Αρχική");

    private final JTextField fullNameField = UiTheme.styleTextField(new JTextField(22));
    private final JTextField emailField = UiTheme.styleTextField(new JTextField(22));
    private final JTextField phoneField = UiTheme.styleTextField(new JTextField(22));
    private final JTextField billingField = UiTheme.styleTextField(new JTextField(22));
    private final JComboBox<ChannelType> channelCombo =
            UiTheme.styleChannelComboBox(new JComboBox<>(ChannelType.values()));
    private final JButton saveProfileButton = UiTheme.primaryButton("Αποθήκευση προφίλ");

    private final JPasswordField currentPassword = UiTheme.stylePasswordField(new JPasswordField(22));
    private final JPasswordField newPassword = UiTheme.stylePasswordField(new JPasswordField(22));
    private final JPasswordField confirmPassword = UiTheme.stylePasswordField(new JPasswordField(22));
    private final JButton changePasswordButton = UiTheme.secondaryButton("Αλλαγή κωδικού");

    private final DefaultTableModel methodsModel = new DefaultTableModel(
            new String[] {"Τύπος", "Στοιχεία", "Προεπιλογή"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable methodsTable = new JTable(methodsModel);
    private final JComboBox<PaymentMethodType> methodTypeCombo =
            UiTheme.stylePaymentMethodComboBox(new JComboBox<>(PaymentMethodType.values()));
    private final JTextField methodDetailsField = UiTheme.styleTextField(new JTextField(18));
    private final JCheckBox methodDefaultCheck = new JCheckBox("Ορισμός ως προεπιλογή");
    private final JButton saveMethodButton = UiTheme.primaryButton("Αποθήκευση μεθόδου");
    private final JButton removeMethodButton = UiTheme.dangerButton("Αφαίρεση");

    private List<PaymentMethodView> displayedMethods = List.of();
    private boolean busy;

    private Runnable backHomeAction = () -> { };
    private Runnable refreshAction = () -> { };
    private Consumer<ProfileUpdate> saveProfileAction = update -> { };
    private PaymentMethodAction savePaymentMethodAction = (type, details, def) -> { };
    private Consumer<PaymentMethodType> removePaymentMethodAction = type -> { };
    private PasswordAction changePasswordAction = (current, next, confirmation) -> { };

    public ProfilePanel() {
        super(new BorderLayout(0, 12));
        setName("profilePanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(14, 20, 18, 20));

        profileUsername.setName("profileUsername");
        profileStatus.setName("profileStatus");
        profileStatus.setForeground(UiTheme.TEXT_SECONDARY);
        refreshButton.setName("profileRefresh");
        backHomeButton.setName("profileBackHome");

        fullNameField.setName("profileFullName");
        emailField.setName("profileEmail");
        phoneField.setName("profilePhone");
        billingField.setName("profileBillingDetails");
        channelCombo.setName("profileChannel");
        saveProfileButton.setName("saveProfileButton");

        currentPassword.setName("profileCurrentPassword");
        newPassword.setName("profileNewPassword");
        confirmPassword.setName("profileConfirmPassword");
        changePasswordButton.setName("changePasswordButton");
        changePasswordButton.addActionListener(e -> {
            if (!busy) {
                changePasswordAction.change(new String(currentPassword.getPassword()),
                        new String(newPassword.getPassword()), new String(confirmPassword.getPassword()));
            }
        });

        methodsTable.setName("paymentMethodsTable");
        methodsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        UiTheme.styleTable(methodsTable);

        methodTypeCombo.setName("paymentMethodType");
        methodDetailsField.setName("paymentMethodDetails");
        methodDefaultCheck.setName("paymentMethodDefault");
        methodDefaultCheck.setOpaque(false);
        methodDefaultCheck.setForeground(UiTheme.TEXT);
        saveMethodButton.setName("savePaymentMethodButton");
        removeMethodButton.setName("removePaymentMethodButton");
        removeMethodButton.setEnabled(false);

        backHomeButton.addActionListener(e -> backHomeAction.run());
        refreshButton.addActionListener(e -> {
            if (!busy) {
                refreshAction.run();
            }
        });
        saveProfileButton.addActionListener(e -> {
            if (!busy) {
                saveProfileAction.accept(new ProfileUpdate(
                        fullNameField.getText(),
                        emailField.getText(),
                        phoneField.getText(),
                        billingField.getText(),
                        (ChannelType) channelCombo.getSelectedItem()));
            }
        });
        saveMethodButton.addActionListener(e -> {
            if (!busy) {
                savePaymentMethodAction.save(
                        (PaymentMethodType) methodTypeCombo.getSelectedItem(),
                        methodDetailsField.getText(),
                        methodDefaultCheck.isSelected());
            }
        });
        removeMethodButton.addActionListener(e -> {
            if (busy) {
                return;
            }
            PaymentMethodView selected = selectedMethod();
            if (selected != null) {
                removePaymentMethodAction.accept(selected.type());
            }
        });
        methodsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                syncMethodSelection();
            }
        });

        add(buildHeader(), BorderLayout.NORTH);
        add(buildContent(), BorderLayout.CENTER);
    }

    private JPanel buildHeader() {
        var top = new JPanel(new BorderLayout(0, 6));
        top.setOpaque(false);

        var left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.add(UiTheme.titleLabel("Το Προφίλ μου"));
        left.add(Box.createVerticalStrut(2));
        left.add(profileUsername);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshButton);
        actions.add(backHomeButton);

        var bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);
        bar.add(left, BorderLayout.WEST);
        bar.add(actions, BorderLayout.EAST);

        top.add(bar, BorderLayout.NORTH);
        top.add(profileStatus, BorderLayout.SOUTH);
        return top;
    }

    private JComponent buildContent() {
        var column = new JPanel();
        column.setBackground(UiTheme.BACKGROUND);
        column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));

        column.add(buildDetailsCard());
        column.add(Box.createVerticalStrut(14));
        column.add(buildPasswordCard());
        column.add(Box.createVerticalStrut(14));
        column.add(buildPaymentMethodsCard());

        var scroll = new JScrollPane(column);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(UiTheme.BACKGROUND);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        return scroll;
    }

    private JPanel buildDetailsCard() {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 12));
        card.add(UiTheme.sectionLabel("Στοιχεία επικοινωνίας & ειδοποιήσεων"), BorderLayout.NORTH);

        var form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        addRow(form, 0, "Ονοματεπώνυμο", fullNameField);
        addRow(form, 1, "Email", emailField);
        addRow(form, 2, "Κινητό", phoneField);
        addRow(form, 3, "Στοιχεία τιμολόγησης", billingField);
        addRow(form, 4, "Κανάλι ειδοποιήσεων", channelCombo);
        card.add(form, BorderLayout.CENTER);

        var footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        footer.setOpaque(false);
        footer.add(saveProfileButton);
        card.add(footer, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildPasswordCard() {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 12));
        card.add(UiTheme.sectionLabel("Κωδικός πρόσβασης"), BorderLayout.NORTH);

        var form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        addRow(form, 0, "Τρέχων κωδικός", currentPassword);
        addRow(form, 1, "Νέος κωδικός", newPassword);
        addRow(form, 2, "Επιβεβαίωση νέου", confirmPassword);
        card.add(form, BorderLayout.CENTER);

        var footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        footer.setOpaque(false);
        footer.add(changePasswordButton);
        card.add(footer, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildPaymentMethodsCard() {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 12));
        card.add(UiTheme.sectionLabel("Μέθοδοι πληρωμής"), BorderLayout.NORTH);

        var tableScroll = UiTheme.styleScrollPane(new JScrollPane(methodsTable));
        tableScroll.setPreferredSize(new java.awt.Dimension(500, 145));
        card.add(tableScroll, BorderLayout.CENTER);

        var editor = new JPanel(new GridBagLayout());
        editor.setOpaque(false);
        addRow(editor, 0, "Τύπος", methodTypeCombo);
        addRow(editor, 1, "Στοιχεία", methodDetailsField);
        methodDetailsField.setToolTipText("Από την κάρτα αποθηκεύονται μόνο τα 4 τελευταία ψηφία.");

        var gbc = new GridBagConstraints();
        gbc.gridx = 1;
        gbc.gridy = 2;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(4, 0, 6, 0);
        editor.add(methodDefaultCheck, gbc);

        var buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(saveMethodButton);
        buttons.add(removeMethodButton);

        var bottom = new JPanel(new BorderLayout(0, 8));
        bottom.setOpaque(false);
        bottom.add(editor, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.SOUTH);
        card.add(bottom, BorderLayout.SOUTH);
        return card;
    }

    private static void addRow(JPanel panel, int row, String text, JComponent field) {
        var gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(5, 0, 5, 14);
        var label = UiTheme.hintLabel(text);
        label.setForeground(UiTheme.TEXT);
        label.setMinimumSize(label.getPreferredSize());
        panel.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(5, 0, 5, 0);
        field.setMinimumSize(new java.awt.Dimension(180, 34));
        panel.add(field, gbc);
    }

    private PaymentMethodView selectedMethod() {
        int row = methodsTable.getSelectedRow();
        if (row < 0 || row >= displayedMethods.size()) {
            return null;
        }
        return displayedMethods.get(row);
    }

    private void syncMethodSelection() {
        if (busy) {
            return;
        }
        PaymentMethodView selected = selectedMethod();
        if (selected != null) {
            methodTypeCombo.setSelectedItem(selected.type());
            methodDetailsField.setText(selected.details() == null ? "" : selected.details());
            methodDefaultCheck.setSelected(selected.isDefault());
        }
        removeMethodButton.setEnabled(!busy && selected != null);
    }

    public void onBackHome(Runnable action) {
        this.backHomeAction = action == null ? () -> { } : action;
    }

    public void onRefresh(Runnable action) {
        this.refreshAction = action == null ? () -> { } : action;
    }

    public void onSaveProfile(Consumer<ProfileUpdate> action) {
        this.saveProfileAction = action == null ? u -> { } : action;
    }

    public void onSavePaymentMethod(PaymentMethodAction action) {
        this.savePaymentMethodAction = action == null ? (t, d, m) -> { } : action;
    }

    public void onRemovePaymentMethod(Consumer<PaymentMethodType> action) {
        this.removePaymentMethodAction = action == null ? t -> { } : action;
    }

    public void onChangePassword(PasswordAction action) {
        this.changePasswordAction = action == null ? (c, n, r) -> { } : action;
    }

    public void clearPasswords() {
        currentPassword.setText("");
        newPassword.setText("");
        confirmPassword.setText("");
    }

    public void showLoading(String message) {
        profileStatus.setForeground(UiTheme.TEXT_SECONDARY);
        profileStatus.setText(message == null ? "Φόρτωση…" : message);
    }

    public void showProfile(Profile profile) {
        profileUsername.setText("Λογαριασμός: " + profile.username());
        profileUsername.revalidate();
        fullNameField.setText(profile.fullName() == null ? "" : profile.fullName());
        emailField.setText(profile.email() == null ? "" : profile.email());
        phoneField.setText(profile.phone() == null ? "" : profile.phone());
        billingField.setText(profile.billingDetails() == null ? "" : profile.billingDetails());
        if (profile.notificationChannel() != null) {
            channelCombo.setSelectedItem(profile.notificationChannel());
        }

        displayedMethods = profile.paymentMethods() == null ? List.of() : List.copyOf(profile.paymentMethods());
        methodsModel.setRowCount(0);
        for (PaymentMethodView method : displayedMethods) {
            methodsModel.addRow(new Object[] {
                    UiTheme.paymentMethodLabel(method.type()),
                    method.details() == null ? "" : method.details(),
                    method.isDefault() ? "Ναι" : "Όχι"
            });
        }
        if (!displayedMethods.isEmpty()) {
            methodsTable.setRowSelectionInterval(0, 0);
        } else {
            methodDetailsField.setText("");
            methodDefaultCheck.setSelected(false);
        }
        syncMethodSelection();
    }

    public void clear() {
        clearPasswords();
        profileUsername.setText(" ");
        fullNameField.setText("");
        emailField.setText("");
        phoneField.setText("");
        billingField.setText("");
        channelCombo.setSelectedItem(ChannelType.EMAIL);
        displayedMethods = List.of();
        methodsModel.setRowCount(0);
        methodDetailsField.setText("");
        methodDefaultCheck.setSelected(false);
        removeMethodButton.setEnabled(false);
        profileStatus.setForeground(UiTheme.TEXT_SECONDARY);
        profileStatus.setText(" ");
    }

    public void showSuccess(String message) {
        profileStatus.setForeground(UiTheme.SUCCESS);
        profileStatus.setText(message == null || message.isBlank() ? " " : message);
    }

    public void showError(String message) {
        profileStatus.setForeground(UiTheme.DANGER);
        profileStatus.setText(message == null || message.isBlank() ? " " : message);
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        refreshButton.setEnabled(!busy);
        backHomeButton.setEnabled(!busy);
        fullNameField.setEnabled(!busy);
        emailField.setEnabled(!busy);
        phoneField.setEnabled(!busy);
        billingField.setEnabled(!busy);
        channelCombo.setEnabled(!busy);
        saveProfileButton.setEnabled(!busy);
        currentPassword.setEnabled(!busy);
        newPassword.setEnabled(!busy);
        confirmPassword.setEnabled(!busy);
        changePasswordButton.setEnabled(!busy);
        methodTypeCombo.setEnabled(!busy);
        methodDetailsField.setEnabled(!busy);
        methodDefaultCheck.setEnabled(!busy);
        saveMethodButton.setEnabled(!busy);
        methodsTable.setEnabled(!busy);
        removeMethodButton.setEnabled(!busy && selectedMethod() != null);
    }
}
