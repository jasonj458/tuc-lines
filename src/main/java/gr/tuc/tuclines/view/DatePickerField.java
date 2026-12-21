package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dialog.ModalityType;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsConfiguration;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/** Πεδίο ημερομηνίας με αναδυόμενο μηνιαίο ημερολόγιο. */
public final class DatePickerField extends JPanel {
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);

    private static final String[] MONTH_NAMES = {
        "Ιανουάριος", "Φεβρουάριος", "Μάρτιος", "Απρίλιος", "Μάιος", "Ιούνιος",
        "Ιούλιος", "Αύγουστος", "Σεπτέμβριος", "Οκτώβριος", "Νοέμβριος", "Δεκέμβριος"
    };
    private static final String[] WEEKDAY_HEADERS = {"Δε", "Τρ", "Τε", "Πε", "Πα", "Σα", "Κυ"};

    private final JTextField field;
    private final JButton trigger;
    private final JPanel popupContent = new JPanel(new BorderLayout(0, 8));
    private JDialog popupDialog;
    private final JComboBox<String> monthCombo = UiTheme.styleComboBox(new JComboBox<>(MONTH_NAMES));
    private final JComboBox<Integer> yearCombo = UiTheme.styleComboBox(new JComboBox<>());
    private final JButton previousMonth = UiTheme.compactSecondaryButton("<", 4, 9);
    private final JButton nextMonth = UiTheme.compactSecondaryButton(">", 4, 9);
    private final JButton todayButton = UiTheme.compactSecondaryButton("Σήμερα", 4, 10);
    private final JLabel legendLabel = UiTheme.hintLabel("Με χρώμα: διαθέσιμα δρομολόγια");
    private final JPanel daysGrid = new JPanel(new GridLayout(0, 7, 3, 3));
    private final List<Runnable> dateChangeListeners = new ArrayList<>();
    private final List<Runnable> datePickedListeners = new ArrayList<>();
    private final List<Consumer<Boolean>> popupVisibilityListeners = new ArrayList<>();
    private final Set<LocalDate> highlightedDates = new HashSet<>();

    private int minYear = 1920;
    private int maxYear = gr.tuc.tuclines.simulation.SystemClock.getInstance().now().getYear() + 5;
    private YearMonth visibleMonth;
    private boolean updatingText;
    private boolean syncingHeader;
    private long lastPopupClosedAt;

    public DatePickerField(LocalDate initialDate) {
        this(initialDate, false);
    }

    public DatePickerField(LocalDate initialDate, boolean compact) {
        super(new BorderLayout(compact ? 4 : 6, 0));
        setOpaque(false);

        String initialText = initialDate == null ? "" : DATE_FORMAT.format(initialDate);
        field = new JTextField(initialText, compact ? 8 : 10);
        if (compact) {
            UiTheme.styleCompactTextField(field);
        } else {
            UiTheme.styleTextField(field);
        }

        visibleMonth = YearMonth.from(initialDate != null ? initialDate
                : gr.tuc.tuclines.simulation.SystemClock.getInstance().now().toLocalDate());

        trigger = compact ? UiTheme.compactSecondaryButton("…", 3, 8) : UiTheme.secondaryButton("Ημερολόγιο");
        trigger.setName("openDatePicker");
        trigger.setToolTipText("Άνοιγμα ημερολογίου");
        trigger.setFocusable(false);
        if (compact) {
            trigger.setPreferredSize(new Dimension(30, 28));
        }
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
        popupContent.setName("datePickerPopup");
        popupContent.setBackground(UiTheme.PANEL_BG);
        popupContent.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)));
        popupContent.setVisible(false);

        previousMonth.setName("prevMonth");
        previousMonth.setFocusable(false);
        previousMonth.addActionListener(event -> {
            YearMonth prev = visibleMonth.minusMonths(1);
            YearMonth minMonth = YearMonth.of(minYear, 1);
            visibleMonth = prev.isBefore(minMonth) ? minMonth : prev;
            renderMonth();
        });

        nextMonth.setName("nextMonth");
        nextMonth.setFocusable(false);
        nextMonth.addActionListener(event -> {
            YearMonth next = visibleMonth.plusMonths(1);
            YearMonth maxMonth = YearMonth.of(maxYear, 12);
            visibleMonth = next.isAfter(maxMonth) ? maxMonth : next;
            renderMonth();
        });

        monthCombo.setName("calendarMonth");
        monthCombo.setPreferredSize(new Dimension(118, 28));
        monthCombo.addActionListener(event -> {
            if (!syncingHeader) {
                int month = monthCombo.getSelectedIndex() + 1;
                if (month >= 1 && month <= 12) {
                    visibleMonth = YearMonth.of(visibleMonth.getYear(), month);
                    renderMonth();
                }
            }
        });

        yearCombo.setName("calendarYear");
        yearCombo.setPreferredSize(new Dimension(74, 28));
        populateYearCombo();
        yearCombo.addActionListener(event -> {
            if (!syncingHeader && yearCombo.getSelectedItem() instanceof Integer year) {
                visibleMonth = YearMonth.of(year, visibleMonth.getMonthValue());
                renderMonth();
            }
        });

        var selectors = new JPanel(new FlowLayout(FlowLayout.CENTER, 4, 0));
        selectors.setOpaque(false);
        selectors.add(monthCombo);
        selectors.add(yearCombo);

        var header = new JPanel(new BorderLayout(6, 0));
        header.setOpaque(false);
        header.add(previousMonth, BorderLayout.WEST);
        header.add(selectors, BorderLayout.CENTER);
        header.add(nextMonth, BorderLayout.EAST);

        daysGrid.setOpaque(false);

        todayButton.setName("todayDateButton");
        todayButton.setFocusable(false);
        todayButton.addActionListener(event -> selectDate(
                gr.tuc.tuclines.simulation.SystemClock.getInstance().now().toLocalDate()));

        legendLabel.setFont(legendLabel.getFont().deriveFont(Font.PLAIN, 11f));
        legendLabel.setVisible(false);

        var footer = new JPanel(new BorderLayout(8, 0));
        footer.setOpaque(false);
        footer.add(legendLabel, BorderLayout.WEST);
        footer.add(todayButton, BorderLayout.EAST);

        popupContent.add(header, BorderLayout.NORTH);
        popupContent.add(daysGrid, BorderLayout.CENTER);
        popupContent.add(footer, BorderLayout.SOUTH);
        renderMonth();
    }

    private void populateYearCombo() {
        boolean wasSyncing = syncingHeader;
        syncingHeader = true;
        try {
            var model = new DefaultComboBoxModel<Integer>();
            int effectiveMin = Math.min(minYear, visibleMonth != null ? visibleMonth.getYear() : minYear);
            int effectiveMax = Math.max(maxYear, visibleMonth != null ? visibleMonth.getYear() : maxYear);
            for (int y = effectiveMax; y >= effectiveMin; y--) {
                model.addElement(y);
            }
            yearCombo.setModel(model);
        } finally {
            syncingHeader = wasSyncing;
        }
    }

    private void togglePopup() {
        if (isPopupVisible()) {
            closePopup();
            return;
        }
        if (System.currentTimeMillis() - lastPopupClosedAt < 200) {
            return;
        }
        openPopup();
    }

    public boolean isPopupVisible() {
        return popupDialog != null && popupDialog.isVisible();
    }

    public void openPopup() {
        LocalDate parsed = tryParseDate();
        visibleMonth = parsed != null ? YearMonth.from(parsed)
                : YearMonth.from(gr.tuc.tuclines.simulation.SystemClock.getInstance().now());
        popupContent.setVisible(true);
        renderMonth();
        if (!isShowing()) {
            return;
        }
        JDialog dialog = ensurePopupDialog();
        dialog.pack();
        Point screenLocation = getLocationOnScreen();
        int x = screenLocation.x;
        int y = screenLocation.y + getHeight();
        Rectangle usableBounds = usableScreenBounds();
        if (usableBounds != null) {
            x = Math.max(usableBounds.x, Math.min(x, usableBounds.x + usableBounds.width - dialog.getWidth()));
            if (y + dialog.getHeight() > usableBounds.y + usableBounds.height) {
                int above = screenLocation.y - dialog.getHeight();
                if (above >= usableBounds.y) {
                    y = above;
                } else {
                    y = Math.max(usableBounds.y, usableBounds.y + usableBounds.height - dialog.getHeight());
                }
            }
        }
        dialog.setLocation(x, y);
        notifyPopupVisibility(true);
        dialog.setVisible(true);
        dialog.requestFocus();
    }

    public void closePopup() {
        boolean wasVisible = isPopupVisible();
        if (popupDialog != null && popupDialog.isVisible()) {
            popupDialog.setVisible(false);
        }
        popupContent.setVisible(false);
        if (wasVisible) {
            lastPopupClosedAt = System.currentTimeMillis();
            notifyPopupVisibility(false);
        }
    }

    private JDialog ensurePopupDialog() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        if (popupDialog != null && popupDialog.getOwner() != owner) {
            popupDialog.dispose();
            popupDialog = null;
        }
        if (popupDialog == null) {
            popupDialog = new JDialog(owner, ModalityType.MODELESS);
            popupDialog.setUndecorated(true);
            popupDialog.setFocusableWindowState(true);
            popupDialog.getContentPane().add(popupContent);
            popupDialog.getRootPane().registerKeyboardAction(
                    event -> closePopup(),
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
                    JComponent.WHEN_IN_FOCUSED_WINDOW);
            popupDialog.addWindowFocusListener(new WindowAdapter() {
                @Override
                public void windowLostFocus(WindowEvent e) {
                    SwingUtilities.invokeLater(() -> {
                        if (popupDialog != null && popupDialog.isVisible()
                                && !popupDialog.isFocused()
                                && !monthCombo.isPopupVisible()
                                && !yearCombo.isPopupVisible()
                                && !isOwnedWindowFocused(popupDialog)) {
                            closePopup();
                        }
                    });
                }
            });
        }
        return popupDialog;
    }

    private static boolean isOwnedWindowFocused(Window parent) {
        for (Window child : parent.getOwnedWindows()) {
            if (child.isVisible() && (child.isFocused() || isOwnedWindowFocused(child))) {
                return true;
            }
        }
        return false;
    }

    private Rectangle usableScreenBounds() {
        GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            return null;
        }
        Rectangle bounds = gc.getBounds();
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        return new Rectangle(
                bounds.x + insets.left,
                bounds.y + insets.top,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom);
    }

    private void notifyPopupVisibility(boolean visible) {
        for (Consumer<Boolean> listener : popupVisibilityListeners) {
            listener.accept(visible);
        }
    }

    private void renderMonth() {
        syncingHeader = true;
        try {
            int year = visibleMonth.getYear();
            if (((DefaultComboBoxModel<Integer>) yearCombo.getModel()).getIndexOf(year) < 0) {
                populateYearCombo();
            }
            monthCombo.setSelectedIndex(visibleMonth.getMonthValue() - 1);
            yearCombo.setSelectedItem(year);
        } finally {
            syncingHeader = false;
        }

        legendLabel.setVisible(!highlightedDates.isEmpty());
        previousMonth.setEnabled(visibleMonth.isAfter(YearMonth.of(minYear, 1)));
        nextMonth.setEnabled(visibleMonth.isBefore(YearMonth.of(maxYear, 12)));
        daysGrid.removeAll();

        for (String dayHeader : WEEKDAY_HEADERS) {
            var label = new JLabel(dayHeader, SwingConstants.CENTER);
            label.setFont(label.getFont().deriveFont(Font.BOLD, 11f));
            label.setForeground(UiTheme.TEXT_SECONDARY);
            daysGrid.add(label);
        }

        int leadingBlanks = visibleMonth.atDay(1).getDayOfWeek().getValue() - 1;
        for (int i = 0; i < leadingBlanks; i++) {
            daysGrid.add(new JLabel(""));
        }

        LocalDate selected = tryParseDate();
        int length = visibleMonth.lengthOfMonth();
        for (int day = 1; day <= length; day++) {
            LocalDate cellDate = visibleMonth.atDay(day);
            var button = new JButton(String.valueOf(day));
            button.setName("calDay-" + day);
            button.setMargin(new Insets(3, 5, 3, 5));
            button.setFocusable(false);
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
                button.setForeground(UiTheme.TEXT);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.BORDER, 1),
                        BorderFactory.createEmptyBorder(3, 5, 3, 5)));
            } else {
                button.setBackground(UiTheme.PANEL_BG);
                button.setForeground(UiTheme.TEXT);
                button.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(UiTheme.GRID, 1),
                        BorderFactory.createEmptyBorder(3, 5, 3, 5)));
            }

            button.addActionListener(event -> selectDate(cellDate));
            daysGrid.add(button);
        }

        daysGrid.revalidate();
        daysGrid.repaint();
        if (popupDialog != null && popupDialog.isVisible()) {
            popupDialog.pack();
        }
    }

    private void selectDate(LocalDate date) {
        setDate(date);
        closePopup();
        for (Runnable listener : datePickedListeners) {
            listener.run();
        }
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

    JPanel popup() {
        return popupContent;
    }

    public void addPopupVisibilityListener(Consumer<Boolean> listener) {
        popupVisibilityListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void setFieldName(String name) {
        field.setName(name);
    }

    public void setYearRange(int minYear, int maxYear) {
        if (minYear > maxYear) {
            throw new IllegalArgumentException("minYear must be <= maxYear");
        }
        this.minYear = minYear;
        this.maxYear = maxYear;
        populateYearCombo();
        renderMonth();
    }

    public String getText() {
        return field.getText();
    }

    public void setText(String text) {
        String normalized = text == null ? "" : text;
        if (!normalized.equals(field.getText())) {
            updatingText = true;
            try {
                field.setText(normalized);
            } finally {
                updatingText = false;
            }
            notifyDateChange();
        }
        LocalDate parsed = tryParseDate();
        if (parsed != null) {
            visibleMonth = YearMonth.from(parsed);
        }
        if (popupContent.isVisible()) {
            renderMonth();
        }
    }

    public void setDate(LocalDate date) {
        if (date == null) {
            setText("");
            return;
        }
        visibleMonth = YearMonth.from(date);
        setText(DATE_FORMAT.format(date));
    }

    public LocalDate parseDate() {
        return LocalDate.parse(field.getText().strip(), DATE_FORMAT);
    }

    public void addDateChangeListener(Runnable listener) {
        dateChangeListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void addDatePickedListener(Runnable listener) {
        datePickedListeners.add(Objects.requireNonNull(listener, "listener"));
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
        if (!enabled) {
            closePopup();
        }
    }

    @Override
    public void removeNotify() {
        closePopup();
        if (popupDialog != null) {
            popupDialog.dispose();
            popupDialog = null;
        }
        super.removeNotify();
    }
}
