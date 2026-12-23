package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;

import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.simulation.SystemClock;

/** Οθόνη σύνδεσης και εγγραφής πελάτη (UC-06, UC-05). */
public final class AuthPanel extends JPanel {

    /** Στοιχεία της φόρμας εγγραφής. */
    public record RegistrationForm(
            String username,
            String password,
            String confirmPassword,
            String fullName,
            String email,
            String phone,
            ChannelType channel,
            String dateOfBirth) { }

    private static final String LOGIN_CARD = "login";
    private static final String REGISTER_CARD = "register";

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel cards = new JPanel(cardLayout);
    private final JLabel authStatus = new JLabel(" ");

    private final JTextField loginUsername = UiTheme.styleTextField(new JTextField(20));
    private final JPasswordField loginPassword = UiTheme.stylePasswordField(new JPasswordField(20));
    private final JButton loginSubmit = UiTheme.primaryButton("Σύνδεση");
    private final JButton switchToRegister = UiTheme.secondaryButton("Δημιουργία λογαριασμού");

    private final JTextField regUsername = UiTheme.styleTextField(new JTextField(20));
    private final JPasswordField regPassword = UiTheme.stylePasswordField(new JPasswordField(20));
    private final JPasswordField regConfirmPassword = UiTheme.stylePasswordField(new JPasswordField(20));
    private final JTextField regFullName = UiTheme.styleTextField(new JTextField(20));
    private final JTextField regEmail = UiTheme.styleTextField(new JTextField(20));
    private final JTextField regPhone = UiTheme.styleTextField(new JTextField(20));
    private final DatePickerField regBirth = new DatePickerField(null, true);
    private final JComboBox<ChannelType> regChannel =
            UiTheme.styleChannelComboBox(new JComboBox<>(ChannelType.values()));
    private final JButton registerSubmit = UiTheme.primaryButton("Εγγραφή");
    private final JButton switchToLogin = UiTheme.secondaryButton("Έχω ήδη λογαριασμό");

    private BiConsumer<String, String> loginAction = (user, pass) -> { };
    private Consumer<RegistrationForm> registerAction = form -> { };
    private boolean busy;

    public AuthPanel() {
        super(new BorderLayout());
        setName("authPanel");
        setBackground(UiTheme.BACKGROUND);

        loginUsername.setName("loginUsername");
        loginPassword.setName("loginPassword");
        loginSubmit.setName("loginSubmit");
        switchToRegister.setName("switchToRegister");

        regUsername.setName("regUsername");
        regPassword.setName("regPassword");
        regConfirmPassword.setName("regConfirmPassword");
        regFullName.setName("regFullName");
        regEmail.setName("regEmail");
        regPhone.setName("regPhone");
        regBirth.setName("regBirth");
        regBirth.setYearRange(1920, SystemClock.getInstance().now().getYear());
        regChannel.setName("regChannel");
        regChannel.setSelectedItem(ChannelType.EMAIL);
        registerSubmit.setName("registerSubmit");
        switchToLogin.setName("switchToLogin");

        authStatus.setName("authStatus");
        authStatus.setForeground(UiTheme.TEXT_SECONDARY);

        loginSubmit.addActionListener(e -> submitLogin());
        loginUsername.addActionListener(e -> {
            if (loginPassword.getPassword().length == 0) {
                loginPassword.requestFocusInWindow();
            } else {
                submitLogin();
            }
        });
        loginPassword.addActionListener(e -> submitLogin());
        switchToRegister.addActionListener(e -> showRegister());

        registerSubmit.addActionListener(e -> submitRegister());
        switchToLogin.addActionListener(e -> showLogin());

        cards.setOpaque(false);
        cards.add(buildLoginCard(), LOGIN_CARD);
        cards.add(buildRegisterCard(), REGISTER_CARD);

        var centerColumn = new JPanel();
        centerColumn.setOpaque(false);
        centerColumn.setLayout(new BoxLayout(centerColumn, BoxLayout.Y_AXIS));
        centerColumn.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        centerColumn.setMaximumSize(new Dimension(560, Integer.MAX_VALUE));
        cards.setPreferredSize(new Dimension(512, cards.getPreferredSize().height));

        var statusWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        statusWrap.setOpaque(false);
        statusWrap.add(authStatus);

        centerColumn.add(cards);
        centerColumn.add(Box.createVerticalStrut(10));
        centerColumn.add(statusWrap);

        var outer = new JPanel(new GridBagLayout());
        outer.setBackground(UiTheme.BACKGROUND);
        var gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        gbc.anchor = GridBagConstraints.NORTH;
        outer.add(centerColumn, gbc);

        var scroll = new JScrollPane(outer);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(UiTheme.BACKGROUND);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        add(scroll, BorderLayout.CENTER);
    }

    private JPanel buildLoginCard() {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                BorderFactory.createEmptyBorder(22, 24, 22, 24)));

        var header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(UiTheme.titleLabel("Σύνδεση στον λογαριασμό"));
        header.add(Box.createVerticalStrut(4));
        header.add(UiTheme.hintLabel("Συνδεθείτε ως πελάτης, προσωπικό λιμένα ή διαχειριστής."));
        card.add(header, BorderLayout.NORTH);

        var form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        addFormRow(form, 0, "Όνομα χρήστη", loginUsername);
        addFormRow(form, 1, "Κωδικός πρόσβασης", loginPassword);
        card.add(form, BorderLayout.CENTER);

        var footer = new JPanel(new BorderLayout(0, 10));
        footer.setOpaque(false);

        var buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(loginSubmit);
        buttons.add(switchToRegister);

        footer.add(buttons, BorderLayout.NORTH);
        card.add(footer, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildRegisterCard() {
        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 14));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                BorderFactory.createEmptyBorder(22, 24, 22, 24)));

        var header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(UiTheme.titleLabel("Εγγραφή νέου πελάτη"));
        header.add(Box.createVerticalStrut(4));
        header.add(UiTheme.hintLabel("Ο κωδικός πρέπει να έχει τουλάχιστον 6 χαρακτήρες."));
        card.add(header, BorderLayout.NORTH);

        var form = new JPanel(new GridBagLayout());
        form.setOpaque(false);
        addFormRow(form, 0, "Όνομα χρήστη", regUsername);
        addFormRow(form, 1, "Κωδικός πρόσβασης", regPassword);
        addFormRow(form, 2, "Επιβεβαίωση κωδικού", regConfirmPassword);
        addFormRow(form, 3, "Ονοματεπώνυμο", regFullName);
        addFormRow(form, 4, "Email", regEmail);
        addFormRow(form, 5, "Κινητό", regPhone);
        addFormRow(form, 6, "Γέννηση (ΗΗ/ΜΜ/ΕΕΕΕ)", regBirth);
        addFormRow(form, 7, "Κανάλι ειδοποιήσεων", regChannel);
        card.add(form, BorderLayout.CENTER);

        var buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        buttons.setOpaque(false);
        buttons.add(registerSubmit);
        buttons.add(switchToLogin);
        card.add(buttons, BorderLayout.SOUTH);
        return card;
    }

    private static void addFormRow(JPanel panel, int row, String labelText, JComponent field) {
        var gbc = new GridBagConstraints();
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(6, 0, 6, 12);
        var label = UiTheme.hintLabel(labelText);
        label.setForeground(UiTheme.TEXT);
        label.setMinimumSize(label.getPreferredSize());
        panel.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(6, 0, 6, 0);
        field.setMinimumSize(new Dimension(180, 34));
        panel.add(field, gbc);
    }

    private void submitLogin() {
        if (busy) {
            return;
        }
        loginAction.accept(loginUsername.getText(), new String(loginPassword.getPassword()));
    }

    private void submitRegister() {
        if (busy) {
            return;
        }
        registerAction.accept(new RegistrationForm(
                regUsername.getText(),
                new String(regPassword.getPassword()),
                new String(regConfirmPassword.getPassword()),
                regFullName.getText(),
                regEmail.getText(),
                regPhone.getText(),
                (ChannelType) regChannel.getSelectedItem(),
                regBirth.getText()));
    }

    public void onLogin(BiConsumer<String, String> action) {
        this.loginAction = action == null ? (u, p) -> { } : action;
    }

    public void onRegister(Consumer<RegistrationForm> action) {
        this.registerAction = action == null ? form -> { } : action;
    }

    public void showLogin() {
        cardLayout.show(cards, LOGIN_CARD);
        showInfo(" ");
        loginUsername.requestFocusInWindow();
    }

    public void showRegister() {
        cardLayout.show(cards, REGISTER_CARD);
        showInfo(" ");
        regUsername.requestFocusInWindow();
    }

    public void showInfo(String message) {
        authStatus.setForeground(UiTheme.TEXT_SECONDARY);
        authStatus.setText(message == null || message.isBlank() ? " " : message);
    }

    public void showError(String message) {
        authStatus.setForeground(UiTheme.DANGER);
        authStatus.setText(message == null || message.isBlank() ? " " : message);
    }

    public void clearPasswords() {
        loginPassword.setText("");
        regPassword.setText("");
        regConfirmPassword.setText("");
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        loginUsername.setEnabled(!busy);
        loginPassword.setEnabled(!busy);
        loginSubmit.setEnabled(!busy);
        switchToRegister.setEnabled(!busy);
        regUsername.setEnabled(!busy);
        regPassword.setEnabled(!busy);
        regConfirmPassword.setEnabled(!busy);
        regFullName.setEnabled(!busy);
        regEmail.setEnabled(!busy);
        regPhone.setEnabled(!busy);
        regBirth.setEnabled(!busy);
        regChannel.setEnabled(!busy);
        registerSubmit.setEnabled(!busy);
        switchToLogin.setEnabled(!busy);
    }
}
