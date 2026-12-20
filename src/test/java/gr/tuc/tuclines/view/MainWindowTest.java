package gr.tuc.tuclines.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.AccountService.AccountInfo;
import gr.tuc.tuclines.interfaces.AccountService.Role;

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

    @Test
    void navigationAdaptsToGuestCustomerStaffAndAdminRoles() throws Exception {
        AtomicInteger authOpened = new AtomicInteger();
        AtomicInteger authClosed = new AtomicInteger();
        AtomicInteger profileOpened = new AtomicInteger();
        AtomicInteger profileClosed = new AtomicInteger();
        AtomicInteger notifOpened = new AtomicInteger();
        AtomicInteger notifClosed = new AtomicInteger();
        AtomicInteger logouts = new AtomicInteger();

        MainWindow.Shell shell = edt(() -> new MainWindow.Shell(
                new TripSearchPanel(List.of("Χανιά", "Πειραιάς"), LocalDate.of(2026, 12, 23)),
                () -> { }, () -> { },
                new BookingPanel(), selection -> { },
                new MyBookingsPanel(), () -> { }, () -> { },
                new AuthPanel(), authOpened::incrementAndGet, authClosed::incrementAndGet,
                new ProfilePanel(), profileOpened::incrementAndGet, profileClosed::incrementAndGet,
                new NotificationsPanel(), notifOpened::incrementAndGet, notifClosed::incrementAndGet,
                logouts::incrementAndGet));

        try {
            assertTrue(edt(() -> named(shell, "navAuth").isVisible()));
            assertFalse(edt(() -> named(shell, "navMyBookings").isVisible()));
            assertFalse(edt(() -> named(shell, "navProfile").isVisible()));
            assertFalse(edt(() -> named(shell, "navNotifications").isVisible()));
            assertFalse(edt(() -> named(shell, "navLogout").isVisible()));

            edt(() -> {
                ((JButton) named(shell, "navAuth")).doClick(0);
                return null;
            });
            assertEquals(1, authOpened.get());

            edt(() -> {
                shell.setSession(new AccountInfo("maria", Role.CUSTOMER));
                return null;
            });
            assertFalse(edt(() -> named(shell, "navAuth").isVisible()));
            assertTrue(edt(() -> named(shell, "navMyBookings").isVisible()));
            assertTrue(edt(() -> named(shell, "navProfile").isVisible()));
            assertTrue(edt(() -> named(shell, "navNotifications").isVisible()));
            assertTrue(edt(() -> named(shell, "navLogout").isVisible()));
            assertTrue(edt(() -> ((JLabel) named(shell, "sessionBadge")).getText().contains("maria")));

            edt(() -> {
                ((JButton) named(shell, "navProfile")).doClick(0);
                return null;
            });
            assertEquals(1, authClosed.get());
            assertEquals(1, profileOpened.get());

            edt(() -> {
                ((JButton) named(shell, "navNotifications")).doClick(0);
                return null;
            });
            assertEquals(1, profileClosed.get());
            assertEquals(1, notifOpened.get());

            edt(() -> {
                ((JButton) named(shell, "navLogout")).doClick(0);
                return null;
            });
            assertEquals(1, notifClosed.get());
            assertEquals(1, logouts.get());

            edt(() -> {
                shell.setSession(new AccountInfo("staff1", Role.PORT_STAFF));
                return null;
            });
            assertFalse(edt(() -> named(shell, "navAuth").isVisible()));
            assertFalse(edt(() -> named(shell, "navMyBookings").isVisible()));
            assertFalse(edt(() -> named(shell, "navProfile").isVisible()));
            assertFalse(edt(() -> named(shell, "navNotifications").isVisible()));
            assertTrue(edt(() -> named(shell, "navLogout").isVisible()));
            assertTrue(edt(() -> ((JLabel) named(shell, "sessionBadge")).getText().contains("Προσωπικό Λιμένα")));

            edt(() -> {
                shell.setSession(new AccountInfo("admin1", Role.ADMIN));
                return null;
            });
            assertFalse(edt(() -> named(shell, "navAuth").isVisible()));
            assertFalse(edt(() -> named(shell, "navMyBookings").isVisible()));
            assertFalse(edt(() -> named(shell, "navProfile").isVisible()));
            assertFalse(edt(() -> named(shell, "navNotifications").isVisible()));
            assertTrue(edt(() -> named(shell, "navLogout").isVisible()));
            assertTrue(edt(() -> ((JLabel) named(shell, "sessionBadge")).getText().contains("Διαχειριστής")));

            edt(() -> {
                shell.setSession(null);
                return null;
            });
            assertTrue(edt(() -> named(shell, "navAuth").isVisible()));
            assertFalse(edt(() -> named(shell, "navLogout").isVisible()));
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
