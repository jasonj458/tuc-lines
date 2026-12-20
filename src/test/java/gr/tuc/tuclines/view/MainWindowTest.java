package gr.tuc.tuclines.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

class MainWindowTest {

    @Test
    void topNavBarSwitchesScreensAndInvokesLifecycleCallbacks() throws Exception {
        AtomicInteger searchOpened = new AtomicInteger();
        AtomicInteger searchClosed = new AtomicInteger();
        AtomicInteger bookingsOpened = new AtomicInteger();
        AtomicInteger bookingsClosed = new AtomicInteger();

        MainWindow.Shell shell = edt(() -> new MainWindow.Shell(
                new TripSearchPanel(List.of("Χανιά", "Πειραιάς"), LocalDate.of(2026, 12, 23)),
                searchOpened::incrementAndGet,
                searchClosed::incrementAndGet,
                new BookingPanel(),
                selection -> { },
                new MyBookingsPanel(),
                bookingsOpened::incrementAndGet,
                bookingsClosed::incrementAndGet));

        try {
            edt(() -> {
                ((JButton) named(shell, "navSearch")).doClick(0);
                return null;
            });
            assertEquals(1, searchOpened.get());
            assertTrue(edt(() -> named(shell, "tripSearchPanel").isVisible()));

            edt(() -> {
                ((JButton) named(shell, "navMyBookings")).doClick(0);
                return null;
            });
            assertEquals(1, searchClosed.get());
            assertEquals(1, bookingsOpened.get());

            edt(() -> {
                ((JButton) named(shell, "navHome")).doClick(0);
                return null;
            });
            assertEquals(1, bookingsClosed.get());
        } finally {
            edt(() -> {
                shell.onWindowClosed();
                return null;
            });
        }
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
