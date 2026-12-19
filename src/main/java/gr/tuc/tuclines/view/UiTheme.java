package gr.tuc.tuclines.view;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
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
    public static final Color INK = new Color(0x0F, 0x17, 0x2A);
    public static final Color MUTED = new Color(0x47, 0x55, 0x69);
    public static final Color BORDER = new Color(0xCB, 0xD5, 0xE1);
    public static final Color GRID = new Color(0xE2, 0xE8, 0xF0);
    public static final Color PRIMARY = new Color(0x0F, 0x4C, 0x81);
    public static final Color SELECTION_BG = new Color(0xE0, 0xF2, 0xFE);
    public static final Color SUCCESS = new Color(0x15, 0x80, 0x3D);
    public static final Color WARNING = new Color(0xB4, 0x53, 0x09);
    public static final Color DANGER = new Color(0xB9, 0x1C, 0x1C);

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
        var button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
        button.setForeground(PRIMARY);
        return button;
    }

    public static JButton dangerButton(String text) {
        var button = new JButton(text);
        button.setFont(button.getFont().deriveFont(Font.BOLD));
        button.setForeground(DANGER);
        return button;
    }

    public static void styleTable(JTable table) {
        table.setRowHeight(34);
        table.setShowVerticalLines(false);
        table.setShowHorizontalLines(true);
        table.setGridColor(GRID);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(SELECTION_BG);
        table.setSelectionForeground(INK);
        table.setBackground(SURFACE);
        table.setForeground(INK);
        table.setFillsViewportHeight(true);

        JTableHeader header = table.getTableHeader();
        header.setPreferredSize(new Dimension(header.getPreferredSize().width, 34));
        header.setFont(header.getFont().deriveFont(Font.BOLD, 12.5f));
        header.setReorderingAllowed(false);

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
