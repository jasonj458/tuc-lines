package gr.tuc.tuclines.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import javax.swing.JLabel;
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

        edt(() -> {
            ((JButton) named(picker.popup(), "nextMonth")).doClick(0);
            ((JButton) named(picker.popup(), "calDay-15")).doClick(0);
            return null;
        });

        assertEquals(LocalDate.of(2027, 1, 15), edt(picker::parseDate));
        assertEquals("15/01/2027", edt(picker::getText));

        edt(() -> {
            ((JButton) named(picker.popup(), "prevMonth")).doClick(0);
            return null;
        });
        boolean hasDecember = edt(() -> findLabelContaining(picker.popup(), "2026"));
        assertTrue(hasDecember);

        edt(() -> {
            ((JButton) named(picker.popup(), "todayDateButton")).doClick(0);
            return null;
        });
        assertEquals(LocalDate.now(), edt(picker::parseDate));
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

    private static boolean findLabelContaining(Container parent, String text) {
        for (Component component : parent.getComponents()) {
            if (component instanceof JLabel label && label.getText() != null && label.getText().contains(text)) {
                return true;
            }
            if (component instanceof Container child && findLabelContaining(child, text)) {
                return true;
            }
        }
        return false;
    }
}
