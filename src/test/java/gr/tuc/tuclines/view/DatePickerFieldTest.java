package gr.tuc.tuclines.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class DatePickerFieldTest {

    @Test
    void formatsParsesAndNotifiesOnDateChange() throws Exception {
        LocalDate initial = LocalDate.of(2026, 12, 20);
        DatePickerField picker = edt(() -> {
            var field = new DatePickerField(initial);
            field.setFieldName("departureDate");
            return field;
        });

        assertEquals("20/12/2026", edt(picker::getText));
        assertEquals(initial, edt(picker::parseDate));

        AtomicInteger changes = new AtomicInteger();
        edt(() -> {
            picker.addDateChangeListener(changes::incrementAndGet);
            picker.setDate(LocalDate.of(2026, 12, 25));
            return null;
        });

        assertEquals("25/12/2026", edt(picker::getText));
        assertEquals(1, changes.get());

        edt(() -> {
            ((JTextField) named(picker, "departureDate")).setText("31/02/2026");
            return null;
        });
        ExecutionException ex = assertThrows(ExecutionException.class, () -> edt(picker::parseDate));
        assertTrue(ex.getCause() instanceof DateTimeParseException);
    }

    @Test
    void navigatesMonthsAndSelectsCalendarDay() throws Exception {
        LocalDate initial = LocalDate.of(2026, 12, 20);
        DatePickerField picker = edt(() -> {
            var field = new DatePickerField(initial);
            field.setHighlightedDates(Set.of(LocalDate.of(2027, 1, 15)));
            return field;
        });

        AtomicInteger pickedCount = new AtomicInteger();
        edt(() -> {
            picker.addDatePickedListener(pickedCount::incrementAndGet);
            ((JButton) named(picker.popup(), "nextMonth")).doClick(0);
            ((JButton) named(picker.popup(), "calDay-15")).doClick(0);
            return null;
        });

        assertEquals(LocalDate.of(2027, 1, 15), edt(picker::parseDate));
        assertEquals("15/01/2027", edt(picker::getText));
        assertEquals(1, pickedCount.get());

        edt(() -> {
            ((JButton) named(picker.popup(), "prevMonth")).doClick(0);
            return null;
        });
        Integer prevYear = edt(() -> (Integer) ((JComboBox<?>) named(picker.popup(), "calendarYear")).getSelectedItem());
        assertEquals(2026, prevYear);

        edt(() -> {
            ((JComboBox<?>) named(picker.popup(), "calendarYear")).setSelectedItem(1995);
            ((JComboBox<?>) named(picker.popup(), "calendarMonth")).setSelectedIndex(4);
            ((JButton) named(picker.popup(), "calDay-14")).doClick(0);
            return null;
        });
        assertEquals(LocalDate.of(1995, 5, 14), edt(picker::parseDate));
        assertEquals("14/05/1995", edt(picker::getText));

        edt(() -> {
            picker.setDate(LocalDate.of(1915, 3, 10));
            ((JButton) named(picker.popup(), "nextMonth")).doClick(0);
            ((JButton) named(picker.popup(), "calDay-11")).doClick(0);
            return null;
        });
        assertEquals(LocalDate.of(1915, 4, 11), edt(picker::parseDate));

        edt(() -> {
            ((JButton) named(picker.popup(), "todayDateButton")).doClick(0);
            picker.setEnabled(false);
            return null;
        });
        assertEquals(gr.tuc.tuclines.simulation.SystemClock.getInstance().now().toLocalDate(),
                edt(picker::parseDate));
        assertFalse(edt(() -> picker.popup().isVisible()));
    }

    private static <T> T edt(Callable<T> task) throws Exception {
        var future = new FutureTask<>(task);
        SwingUtilities.invokeAndWait(future);
        return future.get();
    }

    private static Component named(Container parent, String name) {
        for (Component component : parent.getComponents()) {
            if (Objects.equals(component.getName(), name)) {
                return component;
            }
            if (component instanceof Container child) {
                Component found = named(child, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
