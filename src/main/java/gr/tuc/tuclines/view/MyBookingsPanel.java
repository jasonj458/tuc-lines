package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

import gr.tuc.tuclines.interfaces.CancellationPreview;
import gr.tuc.tuclines.interfaces.CancellationQuote;
import gr.tuc.tuclines.interfaces.PriceDifference;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.SeatCategory;

/** Οθόνες προβολής, τροποποίησης και ακύρωσης κρατήσεων (Storyboards 7.6-7.11). */
public final class MyBookingsPanel extends JPanel {

    private static final String STAGE_LIST = "list";
    private static final String STAGE_DETAILS = "details";
    private static final String STAGE_CHANGE_CATEGORY = "changeCategory";
    private static final String STAGE_CHANGE_PASSENGER = "changePassenger";
    private static final String STAGE_RENAME = "rename";
    private static final String STAGE_CANCEL = "cancel";
    private static final String STAGE_CANCEL_RESULT = "cancelResult";

    private final CardLayout stageLayout = new CardLayout();
    private final JPanel stages = new JPanel(stageLayout);
    private final JLabel statusLabel = new JLabel(" ");

    private final JButton backHomeButton = UiTheme.secondaryButton("Αρχική");
    private final JButton refreshButton = UiTheme.secondaryButton("Ανανέωση");
    private final JButton viewBookingButton = UiTheme.primaryButton("Προβολή κράτησης");
    private final DefaultTableModel bookingsModel = nonEditableModel(
            "Κωδικός", "Διαδρομή", "Αναχώρηση", "Κατάσταση", "Σύνολο");
    private final JTable bookingsTable = new JTable(bookingsModel);

    private final JButton backToListButton = UiTheme.secondaryButton("Οι κρατήσεις μου");
    private final JLabel detailSummaryLabel = new JLabel(" ");
    private final DefaultTableModel ticketsModel = nonEditableModel(
            "Εισιτήριο", "Τύπος", "Στοιχεία", "Κατάσταση", "Τιμή");
    private final JTable ticketsTable = new JTable(ticketsModel);
    private final JButton openChangeCategoryButton = UiTheme.primaryButton("Αλλαγή κατηγορίας");
    private final JButton openChangePassengerButton = UiTheme.secondaryButton("Κατηγορία επιβάτη");
    private final JButton openRenameButton = UiTheme.secondaryButton("Διόρθωση ονόματος");
    private final JButton openCancelButton = UiTheme.dangerButton("Ακύρωση");
    private final JButton resumeButton = UiTheme.primaryButton("Συνέχεια πληρωμής");

    private final JLabel passengerTicketLabel = new JLabel(" ");
    private final JComboBox<PassengerCategory> newPassengerCategoryCombo = UiTheme.styleComboBox(
            new JComboBox<>(PassengerCategory.values()));
    private final JTextField passengerDiscountDocField = UiTheme.styleTextField(new JTextField(18));
    private final JButton quotePassengerButton = UiTheme.primaryButton("Υπολογισμός διαφοράς");
    private final JPanel passengerQuotePanel = UiTheme.cardPanel();
    private final JLabel passengerQuoteLabel = new JLabel(" ");
    private final JButton confirmPassengerButton = UiTheme.primaryButton("Επιβεβαίωση αλλαγής");
    private final JButton cancelPassengerButton = UiTheme.secondaryButton("Επιστροφή");

    private final JLabel categoryTicketLabel = new JLabel(" ");
    private final JComboBox<SeatCategory> newSeatCategoryCombo = UiTheme.styleComboBox(
            new JComboBox<>(SeatCategory.values()));
    private final JButton quoteCategoryButton = UiTheme.primaryButton("Υπολογισμός διαφοράς");
    private final JPanel categoryQuotePanel = UiTheme.cardPanel();
    private final JLabel categoryQuoteLabel = new JLabel(" ");
    private final JButton confirmCategoryButton = UiTheme.primaryButton("Επιβεβαίωση αλλαγής");
    private final JButton cancelCategoryButton = UiTheme.secondaryButton("Επιστροφή");

    private final JLabel currentNameLabel = new JLabel(" ");
    private final JTextField newNameField = UiTheme.styleTextField(new JTextField(24));
    private final JButton confirmRenameButton = UiTheme.primaryButton("Επιβεβαίωση διόρθωσης");
    private final JButton cancelRenameButton = UiTheme.secondaryButton("Επιστροφή");

    private final JLabel cancelBookingHeaderLabel = new JLabel(" ");
    private static final String CANCELLATION_PROMPT =
            "Επίλεξε αν θέλεις ακύρωση ολόκληρης της κράτησης ή μεμονωμένων εισιτηρίων.";
    private final JRadioButton cancelAllRadio = new JRadioButton("Ολόκληρη κράτηση", true);
    private final JRadioButton cancelSelectedRadio = new JRadioButton("Επιλεγμένα εισιτήρια", false);
    private final DefaultTableModel cancelTicketsModel = new DefaultTableModel(
            new String[] {"Επιλογή", "Εισιτήριο", "Στοιχεία", "Τιμή"}, 0) {
        @Override
        public Class<?> getColumnClass(int columnIndex) {
            return columnIndex == 0 ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return column == 0;
        }
    };
    private final JTable cancelTicketsTable = new JTable(cancelTicketsModel);
    private final JButton confirmCancelButton = UiTheme.dangerButton("Επιβεβαίωση ακύρωσης");
    private final JButton cancelCancelButton = UiTheme.secondaryButton("Επιστροφή");

    private final JLabel cancelResultLabel = new JLabel(" ");
    private final JButton finishCancelButton = UiTheme.primaryButton("Επιστροφή στις κρατήσεις μου");

    private List<Ticket> currentTickets = List.of();
    private BookingStatus currentBookingStatus;
    private String currentBookingCode;
    private boolean busy;
    private boolean hasCategoryQuote;
    private boolean hasPassengerQuote;

    @FunctionalInterface
    public interface PassengerQuoteAction {
        void quote(String ticketNumber, PassengerCategory category, String discountDoc);
    }

    private Runnable backHomeAction = () -> { };
    private Runnable refreshAction = () -> { };
    private Consumer<String> openBookingAction = code -> { };
    private Consumer<String> resumeAction = code -> { };
    private BiConsumer<String, SeatCategory> quoteCategoryAction = (ticket, cat) -> { };
    private Runnable confirmCategoryAction = () -> { };
    private PassengerQuoteAction quotePassengerAction = (ticket, cat, doc) -> { };
    private Runnable confirmPassengerAction = () -> { };
    private BiConsumer<String, String> confirmRenameAction = (ticket, name) -> { };
    private BiConsumer<Boolean, List<String>> confirmCancelAction = (all, tickets) -> { };
    private Runnable cancellationSelectionChanged = () -> { };

    public MyBookingsPanel() {
        super(new BorderLayout(0, 12));
        setName("myBookingsPanel");
        setBackground(UiTheme.BACKGROUND);
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        assignComponentNames();
        configureTables();
        configureListeners();

        stages.setOpaque(false);
        stages.add(buildListStage(), STAGE_LIST);
        stages.add(buildDetailsStage(), STAGE_DETAILS);
        stages.add(buildChangeCategoryStage(), STAGE_CHANGE_CATEGORY);
        stages.add(buildChangePassengerStage(), STAGE_CHANGE_PASSENGER);
        stages.add(buildRenameStage(), STAGE_RENAME);
        stages.add(buildCancelStage(), STAGE_CANCEL);
        stages.add(buildCancelResultStage(), STAGE_CANCEL_RESULT);

        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 0, 2));

        add(stages, BorderLayout.CENTER);
        add(statusLabel, BorderLayout.SOUTH);
        updateButtonStates();
    }

    private void assignComponentNames() {
        statusLabel.setName("myBookingsStatus");
        backHomeButton.setName("backToHomeFromBookings");
        refreshButton.setName("refreshBookings");
        viewBookingButton.setName("viewBookingDetails");
        bookingsTable.setName("myBookingsTable");

        backToListButton.setName("backToBookingsList");
        detailSummaryLabel.setName("bookingDetailSummary");
        ticketsTable.setName("bookingTicketsTable");
        openChangeCategoryButton.setName("openChangeCategory");
        openChangePassengerButton.setName("openChangePassengerCategory");
        openRenameButton.setName("openRenamePassenger");
        openCancelButton.setName("openCancelBooking");
        resumeButton.setName("resumeBooking");

        passengerTicketLabel.setName("passengerTicketSummary");
        newPassengerCategoryCombo.setName("newPassengerCategory");
        passengerDiscountDocField.setName("passengerDiscountDoc");
        quotePassengerButton.setName("quotePassengerCategory");
        passengerQuotePanel.setName("passengerQuotePanel");
        passengerQuoteLabel.setName("passengerQuoteSummary");
        confirmPassengerButton.setName("confirmPassengerCategory");
        cancelPassengerButton.setName("cancelPassengerFlow");

        categoryTicketLabel.setName("categoryTicketSummary");
        newSeatCategoryCombo.setName("newSeatCategory");
        quoteCategoryButton.setName("quoteCategoryChange");
        categoryQuotePanel.setName("categoryQuotePanel");
        categoryQuoteLabel.setName("categoryQuoteSummary");
        confirmCategoryButton.setName("confirmCategoryChange");
        cancelCategoryButton.setName("cancelCategoryFlow");

        currentNameLabel.setName("currentPassengerName");
        newNameField.setName("newPassengerName");
        confirmRenameButton.setName("confirmRename");
        cancelRenameButton.setName("cancelRenameFlow");

        cancelBookingHeaderLabel.setName("cancelBookingHeader");
        cancelAllRadio.setName("cancelAllBooking");
        cancelSelectedRadio.setName("cancelSelectedTickets");
        cancelTicketsTable.setName("cancelTicketsTable");
        confirmCancelButton.setName("confirmCancellation");
        cancelCancelButton.setName("cancelCancelFlow");

        cancelResultLabel.setName("cancellationResultSummary");
        finishCancelButton.setName("finishCancellation");
    }

    private void configureTables() {
        UiTheme.styleTable(bookingsTable);
        bookingsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        bookingsTable.getColumnModel().getColumn(0).setPreferredWidth(95);
        bookingsTable.getColumnModel().getColumn(1).setPreferredWidth(210);
        bookingsTable.getColumnModel().getColumn(2).setPreferredWidth(165);
        bookingsTable.getColumnModel().getColumn(3).setPreferredWidth(155);
        bookingsTable.getColumnModel().getColumn(4).setPreferredWidth(110);
        UiTheme.rightAlignColumn(bookingsTable, 4);

        UiTheme.styleTable(ticketsTable);
        ticketsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        ticketsTable.getColumnModel().getColumn(0).setPreferredWidth(105);
        ticketsTable.getColumnModel().getColumn(1).setPreferredWidth(105);
        ticketsTable.getColumnModel().getColumn(2).setPreferredWidth(320);
        ticketsTable.getColumnModel().getColumn(3).setPreferredWidth(115);
        ticketsTable.getColumnModel().getColumn(4).setPreferredWidth(105);
        UiTheme.rightAlignColumn(ticketsTable, 4);

        UiTheme.styleTable(cancelTicketsTable);
        cancelTicketsTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        cancelTicketsTable.putClientProperty("terminateEditOnFocusLost", Boolean.TRUE);
        cancelTicketsTable.getColumnModel().getColumn(0).setMaxWidth(72);
        cancelTicketsTable.getColumnModel().getColumn(1).setPreferredWidth(100);
        cancelTicketsTable.getColumnModel().getColumn(2).setPreferredWidth(380);
        cancelTicketsTable.getColumnModel().getColumn(3).setPreferredWidth(100);
        UiTheme.rightAlignColumn(cancelTicketsTable, 3);

        newSeatCategoryCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list,
                        value instanceof SeatCategory sc ? UiTheme.seatCategoryLabel(sc) : "",
                        index, selected, focus);
            }
        });
        newPassengerCategoryCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value,
                    int index, boolean selected, boolean focus) {
                return super.getListCellRendererComponent(list,
                        value instanceof PassengerCategory pc ? passengerCategoryLabel(pc) : "",
                        index, selected, focus);
            }
        });
    }

    private void configureListeners() {
        backHomeButton.addActionListener(e -> backHomeAction.run());
        refreshButton.addActionListener(e -> refreshAction.run());
        viewBookingButton.addActionListener(e -> openSelectedBooking());
        bookingsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateButtonStates();
            }
        });
        bookingsTable.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && !busy && bookingsTable.rowAtPoint(event.getPoint()) >= 0) {
                    openSelectedBooking();
                }
            }
        });

        backToListButton.addActionListener(e -> refreshAction.run());
        ticketsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateButtonStates();
            }
        });

        openChangeCategoryButton.addActionListener(e -> openCategoryStage());
        openChangePassengerButton.addActionListener(e -> openPassengerStage());
        openRenameButton.addActionListener(e -> openRenameStage());
        openCancelButton.addActionListener(e -> openCancelStage());
        resumeButton.addActionListener(e -> resumeAction.accept(currentBookingCode));

        newSeatCategoryCombo.addActionListener(e -> {
            hasCategoryQuote = false;
            categoryQuotePanel.setVisible(false);
            updateButtonStates();
        });
        quoteCategoryButton.addActionListener(e -> {
            PassengerTicket selected = selectedActivePassengerTicket();
            SeatCategory target = (SeatCategory) newSeatCategoryCombo.getSelectedItem();
            if (selected != null && target != null) {
                quoteCategoryAction.accept(selected.getTicketNumber(), target);
            }
        });
        confirmCategoryButton.addActionListener(e -> confirmCategoryAction.run());
        cancelCategoryButton.addActionListener(e -> {
            clearCategoryQuote();
            stageLayout.show(stages, STAGE_DETAILS);
            showMessage(" ");
        });

        newPassengerCategoryCombo.addActionListener(e -> {
            hasPassengerQuote = false;
            passengerQuotePanel.setVisible(false);
            updateButtonStates();
        });
        quotePassengerButton.addActionListener(e -> {
            PassengerTicket selected = selectedActivePassengerTicket();
            PassengerCategory target = (PassengerCategory) newPassengerCategoryCombo.getSelectedItem();
            if (selected != null && target != null) {
                quotePassengerAction.quote(selected.getTicketNumber(), target,
                        passengerDiscountDocField.getText().strip());
            }
        });
        confirmPassengerButton.addActionListener(e -> confirmPassengerAction.run());
        cancelPassengerButton.addActionListener(e -> {
            clearPassengerQuote();
            stageLayout.show(stages, STAGE_DETAILS);
            showMessage(" ");
        });

        confirmRenameButton.addActionListener(e -> {
            PassengerTicket selected = selectedActivePassengerTicket();
            if (selected != null) {
                confirmRenameAction.accept(selected.getTicketNumber(), newNameField.getText());
            }
        });
        cancelRenameButton.addActionListener(e -> {
            stageLayout.show(stages, STAGE_DETAILS);
            showMessage(" ");
        });

        var radioGroup = new ButtonGroup();
        radioGroup.add(cancelAllRadio);
        radioGroup.add(cancelSelectedRadio);
        cancelAllRadio.addActionListener(e -> resetCancellationChoice());
        cancelSelectedRadio.addActionListener(e -> resetCancellationChoice());
        cancelTicketsModel.addTableModelListener(event -> resetCancellationChoice());

        confirmCancelButton.addActionListener(e -> {
            if (cancelTicketsTable.isEditing()) {
                cancelTicketsTable.getCellEditor().stopCellEditing();
            }
            boolean cancelAll = cancelAllRadio.isSelected();
            List<String> selectedNumbers = new ArrayList<>();
            if (!cancelAll) {
                for (int i = 0; i < cancelTicketsModel.getRowCount(); i++) {
                    if (Boolean.TRUE.equals(cancelTicketsModel.getValueAt(i, 0))) {
                        selectedNumbers.add(Objects.toString(cancelTicketsModel.getValueAt(i, 1), ""));
                    }
                }
            }
            confirmCancelAction.accept(cancelAll, selectedNumbers);
        });
        cancelCancelButton.addActionListener(e -> {
            resetCancellationChoice();
            stageLayout.show(stages, STAGE_DETAILS);
            showMessage(" ");
        });
        finishCancelButton.addActionListener(e -> refreshAction.run());
    }

    private JPanel buildListStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        var left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        left.add(backHomeButton);
        left.add(UiTheme.titleLabel("Οι κρατήσεις μου"));
        var right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        right.setOpaque(false);
        right.add(refreshButton);
        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);

        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 10));
        card.add(UiTheme.hintLabel("Επίλεξε μια κράτηση για προβολή εισιτηρίων, τροποποιήσεις ή ακύρωση."),
                BorderLayout.NORTH);
        var scroll = UiTheme.styleScrollPane(new JScrollPane(bookingsTable));
        card.add(scroll, BorderLayout.CENTER);

        var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        footer.add(viewBookingButton);
        card.add(footer, BorderLayout.SOUTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(card, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildDetailsStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new BorderLayout(12, 0));
        header.setOpaque(false);
        var left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        left.setOpaque(false);
        left.add(backToListButton);
        left.add(UiTheme.titleLabel("Στοιχεία κράτησης"));
        header.add(left, BorderLayout.WEST);

        var summaryCard = UiTheme.cardPanel();
        summaryCard.setLayout(new BorderLayout());
        summaryCard.add(detailSummaryLabel, BorderLayout.CENTER);

        var ticketsCard = UiTheme.cardPanel();
        ticketsCard.setLayout(new BorderLayout(0, 10));
        ticketsCard.add(UiTheme.sectionLabel("Εισιτήρια κράτησης"), BorderLayout.NORTH);
        var scroll = UiTheme.styleScrollPane(new JScrollPane(ticketsTable));
        ticketsCard.add(scroll, BorderLayout.CENTER);

        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(openChangeCategoryButton);
        actions.add(openChangePassengerButton);
        actions.add(openRenameButton);
        actions.add(openCancelButton);
        actions.add(resumeButton);
        ticketsCard.add(actions, BorderLayout.SOUTH);

        var center = new JPanel(new BorderLayout(0, 12));
        center.setOpaque(false);
        center.add(summaryCard, BorderLayout.NORTH);
        center.add(ticketsCard, BorderLayout.CENTER);

        panel.add(header, BorderLayout.NORTH);
        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildChangeCategoryStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.add(cancelCategoryButton);
        header.add(UiTheme.titleLabel("Αλλαγή κατηγορίας θέσης"));

        var card = UiTheme.cardPanel();
        card.setLayout(new GridBagLayout());
        var gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        card.add(categoryTicketLabel, gbc);

        gbc.gridy = 1;
        gbc.gridwidth = 1;
        gbc.weightx = 0;
        var label = new JLabel("Νέα κατηγορία θέσης:");
        label.setLabelFor(newSeatCategoryCombo);
        card.add(label, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(newSeatCategoryCombo, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        var quoteBtnPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        quoteBtnPanel.setOpaque(false);
        quoteBtnPanel.add(quoteCategoryButton);
        card.add(quoteBtnPanel, gbc);

        categoryQuotePanel.setLayout(new BorderLayout(0, 10));
        categoryQuotePanel.add(categoryQuoteLabel, BorderLayout.CENTER);
        var confirmRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        confirmRow.setOpaque(false);
        confirmRow.add(confirmCategoryButton);
        categoryQuotePanel.add(confirmRow, BorderLayout.SOUTH);
        categoryQuotePanel.setVisible(false);

        gbc.gridy = 3;
        gbc.insets = new Insets(12, 6, 6, 6);
        card.add(categoryQuotePanel, gbc);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(card, BorderLayout.NORTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(wrapper, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildChangePassengerStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.add(cancelPassengerButton);
        header.add(UiTheme.titleLabel("Αλλαγή κατηγορίας επιβάτη"));

        var card = UiTheme.cardPanel();
        card.setLayout(new GridBagLayout());
        var gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 2;
        card.add(passengerTicketLabel, gbc);

        gbc.gridy = 1;
        gbc.gridwidth = 1;
        gbc.weightx = 0;
        card.add(new JLabel("Νέα κατηγορία:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(newPassengerCategoryCombo, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        card.add(new JLabel("Δικαιολογητικό:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(passengerDiscountDocField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.EAST;
        card.add(quotePassengerButton, gbc);

        passengerQuotePanel.setLayout(new BorderLayout(0, 10));
        passengerQuotePanel.add(passengerQuoteLabel, BorderLayout.CENTER);
        var confirmRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        confirmRow.setOpaque(false);
        confirmRow.add(confirmPassengerButton);
        passengerQuotePanel.add(confirmRow, BorderLayout.SOUTH);
        passengerQuotePanel.setVisible(false);

        gbc.gridy = 4;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.insets = new Insets(12, 6, 6, 6);
        card.add(passengerQuotePanel, gbc);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(card, BorderLayout.NORTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(wrapper, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildRenameStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.add(cancelRenameButton);
        header.add(UiTheme.titleLabel("Διόρθωση ονόματος επιβάτη"));

        var card = UiTheme.cardPanel();
        card.setLayout(new GridBagLayout());
        var gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0;
        gbc.gridy = 0;
        card.add(new JLabel("Όνομα στο εισιτήριο:"), gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(currentNameLabel, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        var newLabel = new JLabel("Διορθωμένο όνομα:");
        newLabel.setLabelFor(newNameField);
        card.add(newLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        card.add(newNameField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        card.add(UiTheme.hintLabel("Δωρεάν διόρθωση τυπογραφικού λάθους έως 2 χαρακτήρων."), gbc);

        gbc.gridy = 3;
        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.add(confirmRenameButton);
        card.add(actions, gbc);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(card, BorderLayout.NORTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(wrapper, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildCancelStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.add(cancelCancelButton);
        header.add(UiTheme.titleLabel("Ακύρωση κράτησης"));

        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 10));

        var topOptions = new JPanel(new GridBagLayout());
        topOptions.setOpaque(false);
        var gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        gbc.gridx = 0;
        gbc.gridy = 0;
        topOptions.add(cancelBookingHeaderLabel, gbc);
        gbc.gridy = 1;
        cancelAllRadio.setOpaque(false);
        topOptions.add(cancelAllRadio, gbc);
        gbc.gridy = 2;
        cancelSelectedRadio.setOpaque(false);
        topOptions.add(cancelSelectedRadio, gbc);

        var scroll = UiTheme.styleScrollPane(new JScrollPane(cancelTicketsTable));

        var footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        footer.setOpaque(false);
        footer.add(confirmCancelButton);

        card.add(topOptions, BorderLayout.NORTH);
        card.add(scroll, BorderLayout.CENTER);
        card.add(footer, BorderLayout.SOUTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(card, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildCancelResultStage() {
        var panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);

        var header = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        header.setOpaque(false);
        header.add(UiTheme.titleLabel("Επιβεβαίωση ακύρωσης"));

        var card = UiTheme.cardPanel();
        card.setLayout(new BorderLayout(0, 14));
        card.add(cancelResultLabel, BorderLayout.CENTER);
        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
        actions.setOpaque(false);
        actions.add(finishCancelButton);
        card.add(actions, BorderLayout.SOUTH);

        var wrapper = new JPanel(new BorderLayout());
        wrapper.setOpaque(false);
        wrapper.add(card, BorderLayout.NORTH);

        panel.add(header, BorderLayout.NORTH);
        panel.add(wrapper, BorderLayout.CENTER);
        return panel;
    }

    public void onBackHome(Runnable action) {
        this.backHomeAction = Objects.requireNonNull(action);
    }

    public void onRefresh(Runnable action) {
        this.refreshAction = Objects.requireNonNull(action);
    }

    public void onOpenBooking(Consumer<String> action) {
        this.openBookingAction = Objects.requireNonNull(action);
    }

    public void onResumeBooking(Consumer<String> action) {
        resumeAction = Objects.requireNonNull(action);
    }

    public void onQuoteCategoryChange(BiConsumer<String, SeatCategory> action) {
        this.quoteCategoryAction = Objects.requireNonNull(action);
    }

    public void onConfirmCategoryChange(Runnable action) {
        this.confirmCategoryAction = Objects.requireNonNull(action);
    }

    public void onQuotePassengerCategoryChange(PassengerQuoteAction action) {
        this.quotePassengerAction = Objects.requireNonNull(action);
    }

    public void onConfirmPassengerCategoryChange(Runnable action) {
        this.confirmPassengerAction = Objects.requireNonNull(action);
    }

    public void onConfirmRename(BiConsumer<String, String> action) {
        this.confirmRenameAction = Objects.requireNonNull(action);
    }

    public void onConfirmCancellation(BiConsumer<Boolean, List<String>> action) {
        this.confirmCancelAction = Objects.requireNonNull(action);
    }

    public void onCancellationSelectionChanged(Runnable action) {
        cancellationSelectionChanged = Objects.requireNonNull(action);
    }

    public void showCancellationPreview(CancellationPreview preview) {
        String extra = preview.extraCharge().signum() > 0
                ? "<br>Πρόσθετη χρέωση: " + escape(UiTheme.formatCurrency(preview.extraCharge())) : "";
        cancelBookingHeaderLabel.setText("<html>Εισιτήρια: " + escape(String.join(", ", preview.ticketNumbers()))
                + "<br>Επιστροφή: " + escape(UiTheme.formatCurrency(preview.refundAmount()))
                + " · Παρακράτηση: " + escape(UiTheme.formatCurrency(preview.retainedAmount()))
                + extra + "</html>");
        confirmCancelButton.setText("Επιβεβαίωση ακύρωσης");
        showMessage(" ");
    }

    public void resetCancellationChargeNotice() {
        cancelBookingHeaderLabel.setText(CANCELLATION_PROMPT);
        confirmCancelButton.setText("Προεπισκόπηση ακύρωσης");
    }

    private void resetCancellationChoice() {
        cancellationSelectionChanged.run();
        resetCancellationChargeNotice();
        updateButtonStates();
    }

    public void showBookings(List<Booking> bookings, String message) {
        bookingsModel.setRowCount(0);
        for (Booking booking : bookings) {
            var route = booking.getTrip().getRoute();
            String itinerary = route.getDeparturePort().getLocation() + " → " + route.getArrivalPort().getLocation();
            boolean hasCancelled = booking.getTickets().stream()
                    .anyMatch(t -> t.getStatus() == TicketStatus.CANCELLED);
            BigDecimal displayAmount = hasCancelled ? booking.getActiveAmount() : booking.getTotalAmount();
            bookingsModel.addRow(new Object[] {
                    booking.getBookingCode(),
                    itinerary,
                    UiTheme.formatDateTime(booking.getTrip().getDepartureDateTime()),
                    UiTheme.bookingStatusLabel(booking.getStatus()),
                    UiTheme.formatCurrency(displayAmount)
            });
        }
        if (bookingsModel.getRowCount() > 0) {
            bookingsTable.setRowSelectionInterval(0, 0);
        }
        stageLayout.show(stages, STAGE_LIST);
        showMessage(message);
    }

    public void showBookingDetails(Booking booking, List<Ticket> tickets, String message) {
        this.currentTickets = List.copyOf(tickets);
        this.currentBookingStatus = booking.getStatus();
        this.currentBookingCode = booking.getBookingCode();
        this.hasCategoryQuote = false;
        categoryQuotePanel.setVisible(false);

        var route = booking.getTrip().getRoute();
        boolean hasCancelled = tickets.stream().anyMatch(t -> t.getStatus() == TicketStatus.CANCELLED);
        String amountHtml = hasCancelled
                ? "Ενεργή αξία: <b>" + escape(UiTheme.formatCurrency(booking.getActiveAmount()))
                        + "</b> · Καθαρή πληρωμή: <b>" + escape(UiTheme.formatCurrency(booking.getNetPaidAmount())) + "</b>"
                : "Σύνολο: <b>" + escape(UiTheme.formatCurrency(booking.getTotalAmount())) + "</b>";
        detailSummaryLabel.setText("<html><b>Κράτηση " + escape(booking.getBookingCode()) + "</b> · "
                + escape(route.getDeparturePort().getLocation()) + " → "
                + escape(route.getArrivalPort().getLocation()) + " · "
                + escape(UiTheme.formatDateTime(booking.getTrip().getDepartureDateTime())) + "<br>"
                + "Κατάσταση: <b>" + escape(UiTheme.bookingStatusLabel(booking.getStatus()))
                + "</b> · " + amountHtml + "</html>");

        ticketsModel.setRowCount(0);
        for (Ticket ticket : tickets) {
            String type;
            String details;
            if (ticket instanceof PassengerTicket passenger) {
                type = "Επιβάτης";
                String seatNote = passenger.getSeatNumber() != null && !passenger.getSeatNumber().isBlank()
                        && !passenger.getSeatNumber().startsWith("CABIN_")
                        ? " · Θέση " + passenger.getSeatNumber() : "";
                String needsNote = passenger.getSpecialNeeds() != null && !passenger.getSpecialNeeds().isBlank()
                        ? " · Ειδικές ανάγκες: " + passenger.getSpecialNeeds() : "";
                details = passenger.getFullName() + " · "
                        + UiTheme.seatCategoryLabel(passenger.getSeatCategory()) + seatNote + needsNote;
            } else if (ticket instanceof VehicleTicket vehicle) {
                type = "Όχημα";
                details = UiTheme.vehicleCategoryLabel(vehicle.getVehicleCategory())
                        + " " + vehicle.getLicensePlate()
                        + " (Οδηγός: " + vehicle.getDriver().getFullName() + ")";
            } else {
                type = "Εισιτήριο";
                details = ticket.getTicketNumber();
            }
            ticketsModel.addRow(new Object[] {
                    ticket.getTicketNumber(),
                    type,
                    details,
                    UiTheme.ticketStatusLabel(ticket.getStatus()),
                    UiTheme.formatCurrency(ticket.getFinalPrice())
            });
        }
        if (ticketsModel.getRowCount() > 0) {
            ticketsTable.setRowSelectionInterval(0, 0);
        }
        stageLayout.show(stages, STAGE_DETAILS);
        showMessage(message);
    }

    public void showCategoryQuote(PriceDifference difference, String message) {
        BigDecimal due = difference.amountDue();
        String deltaText;
        if (due.signum() > 0) {
            deltaText = "Πρόσθετη χρέωση: <b>" + escape(UiTheme.formatCurrency(due)) + "</b>";
        } else if (due.signum() < 0) {
            deltaText = "Επιστροφή στον πελάτη: <b>" + escape(UiTheme.formatCurrency(due.negate())) + "</b>";
        } else {
            deltaText = "Χωρίς επιπλέον χρέωση (<b>" + escape(UiTheme.formatCurrency(due)) + "</b>)";
        }
        categoryQuoteLabel.setText("<html>Εισιτήριο: <b>" + escape(difference.ticketNumber()) + "</b><br>"
                + "Νέα κατηγορία: <b>" + escape(UiTheme.seatCategoryLabel(difference.requestedCategory())) + "</b><br>"
                + deltaText + "</html>");
        hasCategoryQuote = true;
        categoryQuotePanel.setVisible(true);
        stageLayout.show(stages, STAGE_CHANGE_CATEGORY);
        showMessage(message);
    }

    public void showCancellationResult(CancellationQuote quote) {
        cancelResultLabel.setText("<html><b>Η ακύρωση ολοκληρώθηκε.</b><br><br>"
                + "Κράτηση: <b>" + escape(quote.bookingCode()) + "</b><br>"
                + "Ποσό επιστροφής: <b>" + escape(UiTheme.formatCurrency(quote.refundAmount())) + "</b><br>"
                + "Παρακράτηση: " + escape(UiTheme.formatCurrency(quote.retainedAmount())) + "<br><br>"
                + escape(quote.policy()) + "</html>");
        stageLayout.show(stages, STAGE_CANCEL_RESULT);
        showMessage(" ");
    }

    public void clearCategoryQuote() {
        hasCategoryQuote = false;
        categoryQuotePanel.setVisible(false);
        updateButtonStates();
    }

    public void showPassengerQuote(PassengerCategory newCategory, PriceDifference difference, String message) {
        BigDecimal due = difference.amountDue();
        String deltaText;
        if (due.signum() > 0) {
            deltaText = "Πρόσθετη χρέωση: <b>" + escape(UiTheme.formatCurrency(due)) + "</b>";
        } else if (due.signum() < 0) {
            deltaText = "Επιστροφή στον πελάτη: <b>" + escape(UiTheme.formatCurrency(due.negate())) + "</b>";
        } else {
            deltaText = "Χωρίς επιπλέον χρέωση (<b>" + escape(UiTheme.formatCurrency(due)) + "</b>)";
        }
        passengerQuoteLabel.setText("<html>Εισιτήριο: <b>" + escape(difference.ticketNumber()) + "</b><br>"
                + "Νέα κατηγορία επιβάτη: <b>" + escape(passengerCategoryLabel(newCategory)) + "</b><br>"
                + deltaText + "</html>");
        hasPassengerQuote = true;
        passengerQuotePanel.setVisible(true);
        stageLayout.show(stages, STAGE_CHANGE_PASSENGER);
        showMessage(message);
    }

    public void clearPassengerQuote() {
        hasPassengerQuote = false;
        passengerQuotePanel.setVisible(false);
        updateButtonStates();
    }

    public void showBusy(String message) {
        this.busy = true;
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setText(message);
        updateButtonStates();
    }

    public void showMessage(String message) {
        this.busy = false;
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
        updateButtonStates();
    }

    public void showError(String message) {
        this.busy = false;
        statusLabel.setForeground(UiTheme.DANGER);
        statusLabel.setText(message == null || message.isBlank() ? " " : message);
        updateButtonStates();
    }

    private void openSelectedBooking() {
        int row = bookingsTable.getSelectedRow();
        if (row >= 0) {
            openBookingAction.accept(Objects.toString(bookingsModel.getValueAt(row, 0), ""));
        }
    }

    private void openCategoryStage() {
        PassengerTicket passenger = selectedActivePassengerTicket();
        if (passenger == null) {
            return;
        }
        hasCategoryQuote = false;
        categoryQuotePanel.setVisible(false);
        categoryTicketLabel.setText("Εισιτήριο " + passenger.getTicketNumber() + " · "
                + passenger.getFullName() + " (τρέχουσα θέση: "
                + UiTheme.seatCategoryLabel(passenger.getSeatCategory()) + ")");
        newSeatCategoryCombo.setSelectedItem(passenger.getSeatCategory());
        stageLayout.show(stages, STAGE_CHANGE_CATEGORY);
        showMessage(" ");
    }

    private void openPassengerStage() {
        PassengerTicket passenger = selectedActivePassengerTicket();
        if (passenger == null) {
            return;
        }
        hasPassengerQuote = false;
        passengerQuotePanel.setVisible(false);
        passengerTicketLabel.setText("Εισιτήριο " + passenger.getTicketNumber() + " · "
                + passenger.getFullName() + " (τρέχουσα κατηγορία: "
                + passengerCategoryLabel(passenger.getPassengerCategory()) + ")");
        newPassengerCategoryCombo.setSelectedItem(passenger.getPassengerCategory());
        passengerDiscountDocField.setText(passenger.getDiscountDocumentNumber() == null
                ? "" : passenger.getDiscountDocumentNumber());
        stageLayout.show(stages, STAGE_CHANGE_PASSENGER);
        showMessage(" ");
    }

    private void openRenameStage() {
        PassengerTicket passenger = selectedActivePassengerTicket();
        if (passenger == null) {
            return;
        }
        currentNameLabel.setText(passenger.getFullName());
        newNameField.setText(passenger.getFullName());
        stageLayout.show(stages, STAGE_RENAME);
        showMessage(" ");
        newNameField.requestFocusInWindow();
    }

    private void openCancelStage() {
        if (currentBookingStatus != BookingStatus.CONFIRMED || !hasActiveTickets()) {
            return;
        }
        resetCancellationChoice();
        cancelAllRadio.setSelected(true);
        cancelTicketsModel.setRowCount(0);
        for (Ticket ticket : currentTickets) {
            if (ticket.getStatus() != TicketStatus.ACTIVE) {
                continue;
            }
            String desc;
            if (ticket instanceof PassengerTicket passenger) {
                desc = passenger.getFullName() + " · " + UiTheme.seatCategoryLabel(passenger.getSeatCategory());
            } else if (ticket instanceof VehicleTicket vehicle) {
                desc = UiTheme.vehicleCategoryLabel(vehicle.getVehicleCategory())
                        + " " + vehicle.getLicensePlate();
            } else {
                desc = ticket.getTicketNumber();
            }
            cancelTicketsModel.addRow(new Object[] {
                    Boolean.FALSE,
                    ticket.getTicketNumber(),
                    desc,
                    UiTheme.formatCurrency(ticket.getFinalPrice())
            });
        }
        stageLayout.show(stages, STAGE_CANCEL);
        showMessage(" ");
    }

    private PassengerTicket selectedActivePassengerTicket() {
        int viewRow = ticketsTable.getSelectedRow();
        if (viewRow < 0) {
            return null;
        }
        int row = ticketsTable.convertRowIndexToModel(viewRow);
        if (row < 0 || row >= currentTickets.size()) {
            return null;
        }
        Ticket ticket = currentTickets.get(row);
        if (ticket instanceof PassengerTicket passenger && ticket.getStatus() == TicketStatus.ACTIVE) {
            return passenger;
        }
        return null;
    }

    private boolean hasActiveTickets() {
        return currentTickets.stream().anyMatch(t -> t.getStatus() == TicketStatus.ACTIVE);
    }

    private void updateButtonStates() {
        boolean enabled = !busy;
        backHomeButton.setEnabled(enabled);
        refreshButton.setEnabled(enabled);
        bookingsTable.setEnabled(enabled);
        viewBookingButton.setEnabled(enabled && bookingsTable.getSelectedRow() >= 0);

        backToListButton.setEnabled(enabled);
        ticketsTable.setEnabled(enabled);
        boolean confirmed = currentBookingStatus == BookingStatus.CONFIRMED;
        boolean activePassenger = confirmed && selectedActivePassengerTicket() != null;
        openChangeCategoryButton.setEnabled(enabled && activePassenger);
        openChangePassengerButton.setEnabled(enabled && activePassenger);
        openRenameButton.setEnabled(enabled && activePassenger);
        openCancelButton.setEnabled(enabled && confirmed && hasActiveTickets());
        resumeButton.setVisible(currentBookingStatus == BookingStatus.PENDING);
        resumeButton.setEnabled(enabled && currentBookingCode != null);

        newSeatCategoryCombo.setEnabled(enabled);
        quoteCategoryButton.setEnabled(enabled);
        confirmCategoryButton.setEnabled(enabled && hasCategoryQuote);
        cancelCategoryButton.setEnabled(enabled);

        newPassengerCategoryCombo.setEnabled(enabled);
        passengerDiscountDocField.setEnabled(enabled);
        quotePassengerButton.setEnabled(enabled);
        confirmPassengerButton.setEnabled(enabled && hasPassengerQuote);
        cancelPassengerButton.setEnabled(enabled);

        newNameField.setEnabled(enabled);
        confirmRenameButton.setEnabled(enabled);
        cancelRenameButton.setEnabled(enabled);

        cancelAllRadio.setEnabled(enabled);
        cancelSelectedRadio.setEnabled(enabled);
        cancelTicketsTable.setEnabled(enabled && cancelSelectedRadio.isSelected());
        confirmCancelButton.setEnabled(enabled);
        cancelCancelButton.setEnabled(enabled);
        finishCancelButton.setEnabled(enabled);
    }

    public void clear() {
        currentTickets = List.of();
        currentBookingStatus = null;
        currentBookingCode = null;
        hasCategoryQuote = false;
        hasPassengerQuote = false;
        bookingsModel.setRowCount(0);
        ticketsModel.setRowCount(0);
        cancelTicketsModel.setRowCount(0);
        detailSummaryLabel.setText(" ");
        categoryTicketLabel.setText(" ");
        categoryQuoteLabel.setText(" ");
        passengerTicketLabel.setText(" ");
        passengerQuoteLabel.setText(" ");
        passengerDiscountDocField.setText("");
        currentNameLabel.setText(" ");
        newNameField.setText("");
        cancelBookingHeaderLabel.setText(" ");
        cancelResultLabel.setText(" ");
        statusLabel.setForeground(UiTheme.TEXT_SECONDARY);
        statusLabel.setText(" ");
        stageLayout.show(stages, STAGE_LIST);
        updateButtonStates();
    }

    private static String passengerCategoryLabel(PassengerCategory category) {
        return switch (category) {
            case ADULT -> "Ενήλικας";
            case CHILD -> "Παιδί";
            case INFANT -> "Βρέφος";
            case STUDENT -> "Φοιτητής";
            case ISLAND_RESIDENT -> "Κάτοικος νησιού";
            case LARGE_FAMILY -> "Πολύτεκνος";
            case DISABLED -> "ΑμεΑ";
            case DISABLED_COMPANION -> "Συνοδός ΑμεΑ";
        };
    }

    private static DefaultTableModel nonEditableModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
