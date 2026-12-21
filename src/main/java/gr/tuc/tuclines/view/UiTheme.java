package gr.tuc.tuclines.view;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Insets;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;

import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.TransactionStatus;
import gr.tuc.tuclines.model.booking.TransactionType;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.ExternalService;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.operations.ServiceCallStatus;
import gr.tuc.tuclines.model.users.PaymentMethodType;

/** Κοινά οπτικά στοιχεία, τυπογραφία και ελληνικές μορφοποιήσεις για τις οθόνες Swing. */
public final class UiTheme {

    public static final Color BACKGROUND = new Color(246, 248, 250);
    public static final Color PANEL_BG = Color.WHITE;
    public static final Color HEADER_BG = new Color(240, 244, 248);
    public static final Color TEXT = new Color(24, 34, 48);
    public static final Color TEXT_SECONDARY = new Color(92, 105, 122);
    public static final Color BORDER = new Color(205, 214, 224);
    public static final Color GRID = new Color(228, 233, 240);
    public static final Color PRIMARY = new Color(18, 76, 128);
    public static final Color PRIMARY_HOVER = new Color(13, 59, 102);
    public static final Color SELECTION_BG = new Color(224, 240, 252);
    public static final Color SUCCESS = new Color(25, 125, 62);
    public static final Color WARNING = new Color(176, 86, 12);
    public static final Color DANGER = new Color(182, 32, 32);
    public static final Color DANGER_HOVER = new Color(150, 26, 26);
    public static final Color NAV_BG = new Color(18, 44, 70);
    public static final Color NAV_ACTIVE = new Color(32, 78, 122);
    public static final Color NAV_TEXT = new Color(226, 233, 240);
    public static final Color NAV_ACCENT = new Color(86, 178, 232);

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm");

    private UiTheme() {
    }

    /** Ενεργοποιεί το εγγενές Look & Feel του συστήματος με εφεδρεία στο Nimbus. */
    public static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            try {
                for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                    if ("Nimbus".equals(info.getName())) {
                        UIManager.setLookAndFeel(info.getClassName());
                        break;
                    }
                }
            } catch (Exception ignoredFallback) {
                // Διατηρείται το προεπιλεγμένο Look & Feel.
            }
        }
    }

    public static Border cardBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(12, 16, 12, 16));
    }

    public static JPanel cardPanel() {
        var panel = new JPanel();
        panel.setBackground(PANEL_BG);
        panel.setBorder(cardBorder());
        return panel;
    }

    public static JLabel titleLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(TEXT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 18f));
        return label;
    }

    public static JLabel sectionLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(TEXT);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
        return label;
    }

    public static JLabel hintLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(TEXT_SECONDARY);
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 12f));
        return label;
    }

    public static JButton primaryButton(String text) {
        return filledButton(text, PRIMARY, PRIMARY_HOVER, Color.WHITE, PRIMARY, 6, 14);
    }

    public static JButton dangerButton(String text) {
        return filledButton(text, DANGER, DANGER_HOVER, Color.WHITE, DANGER, 6, 14);
    }

    public static JButton secondaryButton(String text) {
        return filledButton(text, PANEL_BG, HEADER_BG, TEXT, BORDER, 6, 14);
    }

    public static JButton compactSecondaryButton(String text, int vPad, int hPad) {
        return filledButton(text, PANEL_BG, HEADER_BG, TEXT, BORDER, vPad, hPad);
    }

    public static JButton navButton(String text) {
        var button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.PLAIN, 13f));
        button.setContentAreaFilled(false);
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.putClientProperty("navActive", Boolean.FALSE);
        setNavButtonActive(button, false);
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (button.isEnabled() && !Boolean.TRUE.equals(button.getClientProperty("navActive"))) {
                    button.setBackground(NAV_ACTIVE);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (!Boolean.TRUE.equals(button.getClientProperty("navActive"))) {
                    button.setBackground(NAV_BG);
                }
            }
        });
        return button;
    }

    public static void setNavButtonActive(JButton button, boolean active) {
        button.putClientProperty("navActive", active);
        button.setBackground(active ? NAV_ACTIVE : NAV_BG);
        button.setForeground(active ? Color.WHITE : NAV_TEXT);
        button.setFont(button.getFont().deriveFont(active ? Font.BOLD : Font.PLAIN, 13f));
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 3, 0, active ? NAV_ACCENT : NAV_BG),
                BorderFactory.createEmptyBorder(8, 14, 5, 14)));
    }

    private static JButton filledButton(String text, Color bg, Color hoverBg, Color fg, Color borderColor,
            int vPad, int hPad) {
        var button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.BOLD, 12.5f));
        button.setContentAreaFilled(false);
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Border activeBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(borderColor, 1),
                BorderFactory.createEmptyBorder(vPad, hPad, vPad, hPad));
        Border disabledBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(vPad, hPad, vPad, hPad));
        Runnable sync = () -> {
            if (button.isEnabled()) {
                button.setBackground(bg);
                button.setForeground(fg);
                button.setBorder(activeBorder);
            } else {
                button.setBackground(HEADER_BG);
                button.setForeground(TEXT_SECONDARY);
                button.setBorder(disabledBorder);
            }
        };
        sync.run();
        button.addPropertyChangeListener("enabled", evt -> sync.run());
        button.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                if (button.isEnabled()) {
                    button.setBackground(hoverBg);
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (button.isEnabled()) {
                    button.setBackground(bg);
                }
            }
        });
        return button;
    }

    public static JTextField styleTextField(JTextField field) {
        return styleTextField(field, 6, 10, 34);
    }

    public static JPasswordField stylePasswordField(JPasswordField field) {
        styleTextField(field, 6, 10, 34);
        return field;
    }

    public static JTextField styleCompactTextField(JTextField field) {
        return styleTextField(field, 3, 8, 28);
    }

    private static JTextField styleTextField(JTextField field, int vPad, int hPad, int height) {
        field.setBackground(PANEL_BG);
        field.setForeground(TEXT);
        field.setCaretColor(PRIMARY);
        field.setFont(field.getFont().deriveFont(Font.PLAIN, 13f));
        Border normal = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(vPad, hPad, vPad, hPad));
        Border focused = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PRIMARY, 2),
                BorderFactory.createEmptyBorder(Math.max(0, vPad - 1), Math.max(0, hPad - 1),
                        Math.max(0, vPad - 1), Math.max(0, hPad - 1)));
        field.setBorder(normal);
        field.setPreferredSize(new Dimension(field.getPreferredSize().width, height));
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusGained(FocusEvent e) {
                field.setBorder(focused);
            }

            @Override
            public void focusLost(FocusEvent e) {
                field.setBorder(normal);
            }
        });
        return field;
    }

    public static <T> JComboBox<T> styleComboBox(JComboBox<T> combo) {
        combo.setBackground(PANEL_BG);
        combo.setForeground(TEXT);
        combo.setFont(combo.getFont().deriveFont(Font.PLAIN, 13f));
        return combo;
    }

    public static JComboBox<ChannelType> styleChannelComboBox(JComboBox<ChannelType> combo) {
        styleComboBox(combo);
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof ChannelType ch) {
                    setText(channelLabel(ch));
                }
                return this;
            }
        });
        return combo;
    }

    public static JComboBox<PaymentMethodType> stylePaymentMethodComboBox(JComboBox<PaymentMethodType> combo) {
        styleComboBox(combo);
        combo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                    boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof PaymentMethodType type) {
                    setText(paymentMethodLabel(type));
                }
                return this;
            }
        });
        return combo;
    }

    public static JTextArea styleTextArea(JTextArea area) {
        area.setBackground(PANEL_BG);
        area.setForeground(TEXT);
        area.setFont(area.getFont().deriveFont(Font.PLAIN, 13.5f));
        area.setMargin(new Insets(12, 14, 12, 14));
        return area;
    }

    public static JScrollPane styleScrollPane(JScrollPane scroll) {
        scroll.getViewport().setBackground(PANEL_BG);
        scroll.setBorder(BorderFactory.createLineBorder(BORDER, 1));
        return scroll;
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(36);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(GRID);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(SELECTION_BG);
        table.setSelectionForeground(TEXT);
        table.setBackground(PANEL_BG);
        table.setForeground(TEXT);
        table.setFont(table.getFont().deriveFont(Font.PLAIN, 13f));
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setFont(header.getFont().deriveFont(Font.BOLD, 12.5f));
        header.setReorderingAllowed(false);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(tbl, value, false, false, row, column);
                setBackground(HEADER_BG);
                setForeground(TEXT);
                setFont(tbl.getTableHeader().getFont());
                setHorizontalAlignment(SwingConstants.LEFT);
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                        BorderFactory.createEmptyBorder(8, 10, 8, 10)));
                return this;
            }
        });

        table.setDefaultRenderer(Object.class, paddedRenderer(SwingConstants.LEFT));
    }

    public static void rightAlignColumn(JTable table, int columnIndex) {
        table.getColumnModel().getColumn(columnIndex).setCellRenderer(paddedRenderer(SwingConstants.RIGHT));
    }

    private static DefaultTableCellRenderer paddedRenderer(int alignment) {
        return new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                Component component = super.getTableCellRendererComponent(
                        table, value, isSelected, hasFocus, row, column);
                if (component instanceof JComponent jc) {
                    jc.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
                }
                setHorizontalAlignment(alignment);
                return component;
            }
        };
    }

    public static String formatCurrency(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("el-GR")).format(amount);
    }

    public static String formatDateTime(LocalDateTime dateTime) {
        return DATE_TIME.format(dateTime);
    }

    public static String bookingStatusLabel(BookingStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case PENDING -> "Σε εκκρεμότητα";
            case CONFIRMED -> "Επιβεβαιωμένη";
            case EXPIRED -> "Έληξε";
            case CANCELLED -> "Ακυρωμένη";
            case COMPLETED -> "Ολοκληρωμένη";
        };
    }

    public static String ticketStatusLabel(TicketStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case ACTIVE -> "Ενεργό";
            case CANCELLED -> "Ακυρωμένο";
            case NO_SHOW -> "Μη εμφάνιση";
        };
    }

    public static String seatCategoryLabel(SeatCategory category) {
        if (category == null) {
            return "";
        }
        return switch (category) {
            case DECK -> "Κατάστρωμα";
            case NUMBERED_SEAT -> "Αριθμημένη θέση";
            case CABIN_2_BED -> "Δίκλινη καμπίνα";
            case CABIN_4_BED -> "Τετράκλινη καμπίνα";
        };
    }

    public static String vehicleCategoryLabel(VehicleCategory category) {
        if (category == null) {
            return "";
        }
        return switch (category) {
            case CAR -> "Ι.Χ.";
            case MOTORCYCLE -> "Μοτοσικλέτα";
            case TRUCK -> "Φορτηγό";
        };
    }

    public static String channelLabel(ChannelType channel) {
        if (channel == null) {
            return "";
        }
        return switch (channel) {
            case EMAIL -> "Email";
            case SMS -> "SMS";
            case IN_APP -> "Εντός εφαρμογής";
        };
    }

    public static String notificationStatusLabel(NotificationStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case SENT -> "Απεστάλη";
            case FAILED -> "Απέτυχε";
            case PENDING -> "Εκκρεμεί";
        };
    }

    public static String paymentMethodLabel(PaymentMethodType type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case CARD -> "Κάρτα";
            case IRIS -> "IRIS";
        };
    }

    public static String roleLabel(AccountService.Role role) {
        if (role == null) {
            return "";
        }
        return switch (role) {
            case CUSTOMER -> "Πελάτης";
            case PORT_STAFF -> "Προσωπικό Λιμένα";
            case ADMIN -> "Διαχειριστής";
        };
    }

    public static String tripStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "SCHEDULED" -> "Προγραμματισμένο";
            case "CHECK_IN_OPEN" -> "Check-in ανοιχτό";
            case "CHECK_IN_CLOSED" -> "Check-in κλειστό";
            case "DELAYED" -> "Με καθυστέρηση";
            case "DEPARTED" -> "Αναχώρησε";
            case "COMPLETED" -> "Ολοκληρώθηκε";
            case "CANCELLED" -> "Ακυρωμένο";
            default -> status;
        };
    }

    public static String transactionTypeLabel(TransactionType type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case CHARGE -> "Χρέωση";
            case REFUND -> "Επιστροφή";
            case REVERSAL -> "Αντιλογισμός";
            case WALLET_DEBIT -> "Χρέωση wallet";
            case WALLET_CREDIT -> "Πίστωση wallet";
            case SETTLEMENT -> "Εξόφληση";
        };
    }

    public static String transactionStatusLabel(TransactionStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case PENDING -> "Σε εκκρεμότητα";
            case SUCCEEDED -> "Επιτυχής";
            case FAILED -> "Αποτυχία";
        };
    }

    public static String externalServiceLabel(ExternalService service) {
        if (service == null) {
            return "";
        }
        return switch (service) {
            case PAYMENT_GATEWAY -> "Πάροχος πληρωμών";
            case WEATHER_SERVICE -> "Υπηρεσία καιρού";
            case AGENCY_SERVICE -> "Υπηρεσία πρακτορείων";
        };
    }

    public static String serviceCallStatusLabel(ServiceCallStatus status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case PENDING -> "Εκκρεμής";
            case RETRYING -> "Επανάληψη";
            case SUCCEEDED -> "Ολοκληρώθηκε";
            case ABANDONED -> "Εγκαταλείφθηκε";
        };
    }

    public static String salesCategoryLabel(String category) {
        if (category == null || category.isBlank()) {
            return "";
        }
        try {
            return seatCategoryLabel(SeatCategory.valueOf(category));
        } catch (IllegalArgumentException ignored) {
            try {
                return vehicleCategoryLabel(VehicleCategory.valueOf(category));
            } catch (IllegalArgumentException ignoredVehicle) {
                return category;
            }
        }
    }

    public static String formatDateTimeOrRaw(String value) {
        if (value == null || value.isBlank()) {
            return "—";
        }
        try {
            return formatDateTime(LocalDateTime.parse(value));
        } catch (RuntimeException ignored) {
            return value;
        }
    }
}
