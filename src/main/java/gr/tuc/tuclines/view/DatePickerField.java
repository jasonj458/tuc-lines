package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.ActionListener;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * Editable date field paired with a popup monthly calendar picker.
 */
public final class DatePickerField extends JPanel {
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final DateTimeFormatter MONTH_YEAR_FORMAT = DateTimeFormatter.ofPattern(
            "LLLL uuuu", Locale.forLanguageTag("el"));
    private static final String[] WEEKDAY_HEADERS = {"Δε", "Τρ", "Τε", "Πε", "Πα", "Σα", "Κυ"};

    private final JTextField field;
    private final JButton trigger = new JButton("Ημερολόγιο");
    private final JPopupMenu popup = new JPopupMenu();
    private final JLabel monthLabel = new JLabel("", SwingConstants.CENTER);
    private final JButton previousMonth = new JButton("<");
    private final JButton nextMonth = new JButton(">");
    private final JButton todayButton = new JButton("Σήμερα");
    private final JPanel daysGrid = new JPanel(new GridLayout(0, 7, 3, 3));
    private final List<Runnable> dateChangeListeners = new ArrayList<>();
    private final Set<LocalDate> highlightedDates = new HashSet<>();

    private YearMonth visibleMonth;
    private boolean updatingText;

    public DatePickerField(LocalDate initialDate) {
        super(new BorderLayout(6, 0));
        Objects.requireNonNull(initialDate, "initialDate");
        setOpaque(false);

        field = new JTextField(DATE_FORMAT.format(initialDate), 10);
        visibleMonth = YearMonth.from(initialDate);

        trigger.setName("openDatePicker");
        trigger.setFocusable(false);
        trigger.addActionListener(event -> togglePopup());

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                if (!updatingText) {
                    notifyDateChange();
                }
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                if (!updatingText) {
                    notifyDateChange();
                }
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                if (!updatingText) {
                    notifyDateChange();
                }
            }
        });

        add(field, BorderLayout.CENTER);
        add(trigger, BorderLayout.EAST);

        buildPopup();
    }

    private void buildPopup() {
        popup.setName("datePickerPopup");
        popup.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        var root = new JPanel(new BorderLayout(0, 8));
        root.setBackground(UiTheme.SURFACE);

        previousMonth.setName("prevMonth");
        previousMonth.setMargin(new Insets(2, 8, 2, 8));
        previousMonth.addActionListener(event -> {
            visibleMonth = visibleMonth.minusMonths(1);
            renderMonth();
        });

        nextMonth.setName("nextMonth");
        nextMonth.setMargin(new Insets(2, 8, 2, 8));
        nextMonth.addActionListener(event -> {
            visibleMonth = visibleMonth.plusMonths(1);
            renderMonth();
        });

        monthLabel.setFont(monthLabel.getFont().deriveFont(Font.BOLD, 13f));
        monthLabel.setForeground(UiTheme.INK);

        var header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.add(previousMonth, BorderLayout.WEST);
        header.add(monthLabel, BorderLayout.CENTER);
        header.add(nextMonth, BorderLayout.EAST);

        daysGrid.setOpaque(false);

        todayButton.setName("todayDateButton");
        todayButton.addActionListener(event -> selectDate(LocalDate.now()));

        var footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        var legend = new JLabel("Με χρώμα: διαθέσιμα δρομολόγια");
        legend.setFont(legend.getFont().deriveFont(Font.PLAIN, 11f));
        legend.setForeground(UiTheme.MUTED);
        footer.add(legend, BorderLayout.WEST);
        footer.add(todayButton, BorderLayout.EAST);

        root.add(header, BorderLayout.NORTH);
        root.add(daysGrid, BorderLayout.CENTER);
        root.add(footer, BorderLayout.SOUTH);

        popup.add(root);
        renderMonth();
    }

    private void togglePopup() {
        if (popup.isVisible()) {
            popup.setVisible(false);
            return;
        }
        LocalDate parsed = tryParseDate();
        visibleMonth = parsed != null ? YearMonth.from(parsed) : YearMonth.now();
        renderMonth();
        popup.show(this, 0, getHeight());
    }

    private void renderMonth() {
        monthLabel.setText(capitalize(MONTH_YEAR_FORMAT.format(visibleMonth.atDay(1))));
        daysGrid.removeAll();

        for (String dayHeader : WEEKDAY_HEADERS) {
            var label = new JLabel(dayHeader, SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
            label.setForeground(UiTheme.MUTED);
            daysGrid.add(label);
        }

        int leadingBlanks = visibleMonth.atDay(1).getDayOfWeek().getValue() - 1;
        for (int i = 0; i < leadingBlanks; i++) {
            var spacer = new JLabel("");
            daysGrid.add(spacer);
        }

        LocalDate selected = tryParseDate();
        int length = visibleMonth.lengthOfMonth();
        for (int day = 1; day <= length; day++) {
            LocalDate cellDate = visibleMonth.atDay(day);
            var button = new JButton(String.valueOf(day));
            button.setName("calDay-" + day);
            button.setMargin(new Insets(3, 5, 3, 5));
            button.setFocusPainted(false);
            button.setContentAreaFilled(false);
            button.setOpaque(true);

            boolean isSelected = cellDate.equals(selected);
            boolean isHighlighted = highlightedDates.contains(cellDate);
            if (isSelected) {
                button.setBackground(UiTheme.PRIMARY);
                button.setForeground(Color.WHITE);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.PRIMARY, 1),
                        BorderFactory.createEmptyBorder(3, 5, 3, 5)));
            } else if (isHighlighted) {
                button.setBackground(UiTheme.SELECTION_BG);
                button.setForeground(UiTheme.INK);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                        BorderFactory.createEmptyBorder(3, 5, 3, 5)));
            } else {
                button.setBackground(UiTheme.SURFACE);
                button.setForeground(UiTheme.INK);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.GRID, 1),
                        BorderFactory.createEmptyBorder(3, 5, 3, 5)));
            }

            button.addActionListener(event -> selectDate(cellDate));
            daysGrid.add(button);
        }

        daysGrid.revalidate();
        daysGrid.repaint();
        popup.pack();
    }

    private void selectDate(LocalDate date) {
        setDate(date);
        popup.setVisible(false);
    }

    private LocalDate tryParseDate() {
        try {
            return parseDate();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private void notifyDateChange() {
        for (Runnable listener : dateChangeListeners) {
            listener.run();
        }
    }

    private static String capitalize(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return Character.toUpperCase(value.charAt(0)) + value.substring(1);
    }

    JPopupMenu popup() {
        return popup;
    }

    public void setFieldName(String name) {
        field.setName(name);
    }

    public String getText() {
        return field.getText();
    }

    public void setDate(LocalDate date) {
        Objects.requireNonNull(date, "date");
        visibleMonth = YearMonth.from(date);
        String formatted = DATE_FORMAT.format(date);
        if (!formatted.equals(field.getText())) {
            updatingText = true;
            try {
                field.setText(formatted);
            } finally {
                updatingText = false;
            }
            notifyDateChange();
        }
        if (popup.isVisible()) {
            renderMonth();
        }
    }

    public LocalDate parseDate() {
        return LocalDate.parse(field.getText().strip(), DATE_FORMAT);
    }

    public void addDateChangeListener(Runnable listener) {
        dateChangeListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void addActionListener(ActionListener listener) {
        field.addActionListener(listener);
    }

    public void setHighlightedDates(Set<LocalDate> dates) {
        highlightedDates.clear();
        if (dates != null) {
            highlightedDates.addAll(dates);
        }
        renderMonth();
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        field.setEnabled(enabled);
        trigger.setEnabled(enabled);
    }
}
