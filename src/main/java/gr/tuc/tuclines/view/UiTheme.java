package gr.tuc.tuclines.view;

import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import javax.swing.border.Border;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;

import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/** Κοινά οπτικά στοιχεία, τυπογραφία και ελληνικές μορφοποιήσεις για τις οθόνες Swing. */
public final class UiTheme {

    public static final Color CANVAS = new Color(0xF8, 0xFA, 0xFC);
    public static final Color SURFACE = Color.WHITE;
    public static final Color SURFACE_ALT = new Color(0xF1, 0xF5, 0xF9);
    public static final Color INK = new Color(0x0F, 0x17, 0x2A);
    public static final Color MUTED = new Color(0x47, 0x55, 0x69);
    public static final Color BORDER = new Color(0xCB, 0xD5, 0xE1);
    public static final Color GRID = new Color(0xE2, 0xE8, 0xF0);
    public static final Color PRIMARY = new Color(0x0F, 0x4C, 0x81);
    public static final Color PRIMARY_HOVER = new Color(0x0B, 0x3B, 0x66);
    public static final Color SELECTION_BG = new Color(0xE0, 0xF2, 0xFE);
    public static final Color SUCCESS = new Color(0x15, 0x80, 0x3D);
    public static final Color WARNING = new Color(0xB4, 0x53, 0x09);
    public static final Color DANGER = new Color(0xB9, 0x1C, 0x1C);
    public static final Color DANGER_HOVER = new Color(0x99, 0x1B, 0x1B);
    public static final Color NAV_BG = new Color(0x0F, 0x29, 0x42);
    public static final Color NAV_ACTIVE = new Color(0x1D, 0x4E, 0x7A);
    public static final Color NAV_TEXT = new Color(0xE2, 0xE8, 0xF0);
    public static final Color ACCENT_LINE = new Color(0x38, 0xBD, 0xF8);

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");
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

    public static JPanel surfaceCard() {
        var panel = new JPanel();
        panel.setBackground(SURFACE);
        panel.setBorder(cardBorder());
        return panel;
    }

    public static JLabel titleLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(INK);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 18f));
        return label;
    }

    public static JLabel sectionLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(INK);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 14f));
        return label;
    }

    public static JLabel mutedLabel(String text) {
        var label = new JLabel(text);
        label.setForeground(MUTED);
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 12f));
        return label;
    }

    public static JButton primaryButton(String text) {
        return filledButton(text, PRIMARY, PRIMARY_HOVER, Color.WHITE, PRIMARY);
    }

    public static JButton dangerButton(String text) {
        return filledButton(text, DANGER, DANGER_HOVER, Color.WHITE, DANGER);
    }

    public static JButton secondaryButton(String text) {
        return filledButton(text, SURFACE, SURFACE_ALT, INK, BORDER);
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
                BorderFactory.createMatteBorder(0, 0, 3, 0, active ? ACCENT_LINE : NAV_BG),
                BorderFactory.createEmptyBorder(8, 14, 5, 14)));
    }

    private static JButton filledButton(String text, Color bg, Color hoverBg, Color fg, Color borderColor) {
        var button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.BOLD, 12.5f));
        button.setContentAreaFilled(false);
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        Border activeBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(borderColor, 1),
                BorderFactory.createEmptyBorder(6, 14, 6, 14));
        Border disabledBorder = BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1),
                BorderFactory.createEmptyBorder(6, 14, 6, 14));
        Runnable sync = () -> {
            if (button.isEnabled()) {
                button.setBackground(bg);
                button.setForeground(fg);
                button.setBorder(activeBorder);
            } else {
                button.setBackground(SURFACE_ALT);
                button.setForeground(MUTED);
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

    public static JTextField styleCompactTextField(JTextField field) {
        return styleTextField(field, 3, 8, 28);
    }

    private static JTextField styleTextField(JTextField field, int vPad, int hPad, int height) {
        field.setBackground(SURFACE);
        field.setForeground(INK);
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
        combo.setBackground(SURFACE);
        combo.setForeground(INK);
        combo.setFont(combo.getFont().deriveFont(Font.PLAIN, 13f));
        combo.setPreferredSize(new Dimension(combo.getPreferredSize().width, 34));
        return combo;
    }

    public static JTextArea styleTextArea(JTextArea area) {
        area.setBackground(SURFACE);
        area.setForeground(INK);
        area.setFont(area.getFont().deriveFont(Font.PLAIN, 13.5f));
        area.setMargin(new java.awt.Insets(12, 14, 12, 14));
        return area;
    }

    public static JScrollPane styleScrollPane(JScrollPane scroll) {
        scroll.getViewport().setBackground(SURFACE);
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
        table.setSelectionForeground(INK);
        table.setBackground(SURFACE);
        table.setForeground(INK);
        table.setFont(table.getFont().deriveFont(Font.PLAIN, 13f));
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 36));
        header.setFont(header.getFont().deriveFont(Font.BOLD, 12.5f));
        header.setReorderingAllowed(false);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable tbl, Object value,
                    boolean isSelected, boolean hasFocus, int row, int column) {
                super.getTableCellRendererComponent(tbl, value, false, false, row, column);
                setBackground(SURFACE_ALT);
                setForeground(INK);
                setFont(tbl.getTableHeader().getFont());
                setHorizontalAlignment(SwingConstants.LEFT);
                setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER),
                        BorderFactory.createEmptyBorder(0, 10, 0, 10)));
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

    public static String formatDate(LocalDate date) {
        return DATE.format(date);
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
}
