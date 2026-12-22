package gr.tuc.tuclines.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AccountException;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.AccountService.AccountInfo;
import gr.tuc.tuclines.interfaces.AccountService.Role;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.BookingService;
import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.service.AccountServiceImpl;
import gr.tuc.tuclines.service.NotificationQueryServiceImpl;
import gr.tuc.tuclines.view.AuthPanel;
import gr.tuc.tuclines.view.DatePickerField;
import gr.tuc.tuclines.view.BookingPanel;
import gr.tuc.tuclines.view.NotificationsPanel;
import gr.tuc.tuclines.view.ProfilePanel;

class AccountUiControllersTest {

    private InMemoryDAOFactory daos;
    private volatile String session;
    private AccountServiceImpl accounts;
    private NotificationQueryServiceImpl notificationService;

    @BeforeEach
    void setUp() {
        daos = new InMemoryDAOFactory();
        session = null;
        accounts = new AccountServiceImpl(daos.getUserDAO(), () -> session);
        notificationService = new NotificationQueryServiceImpl(() -> session, daos.getUserDAO());

        daos.getUserDAO().save("maria", new Customer("maria", "secret1", "Μαρία Παπά",
                "maria@example.com", "6900000000", "ΑΦΜ 111", ChannelType.EMAIL));
        var chania = new Port("CHQ", "Σούδα", "Χανιά", new java.math.BigDecimal("2.00"));
        daos.getUserDAO().save("staff1", new PortStaff("staff1", "staffpw", "PS-1", chania));
        daos.getUserDAO().save("admin1", new Admin("admin1", "adminpw", "ADM-1"));
    }

    @Test
    void loginSupportsCustomerStaffAdminAndRejectsBadCredentials() throws Exception {
        var authPanel = edt(AuthPanel::new);
        var authenticated = new AtomicReference<AccountInfo>();
        var controller = new AuthController(authPanel, accounts, authenticated::set);
        authPanel.onLogin(controller::login);

        edt(() -> {
            controller.openLogin();
            ((JTextField) named(authPanel, "loginUsername")).setText(" ");
            ((JPasswordField) named(authPanel, "loginPassword")).setText("secret1");
            ((JButton) named(authPanel, "loginSubmit")).doClick(0);
            return null;
        });
        assertTrue(edt(() -> ((JLabel) named(authPanel, "authStatus")).getText()).contains("Συμπληρώστε"));
        assertNull(authenticated.get());

        edt(() -> {
            ((JTextField) named(authPanel, "loginUsername")).setText("maria");
            ((JPasswordField) named(authPanel, "loginPassword")).setText("wrong");
            ((JButton) named(authPanel, "loginSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JLabel) named(authPanel, "authStatus")).getText().contains("Λάθος")));
        assertNull(authenticated.get());

        edt(() -> {
            ((JTextField) named(authPanel, "loginUsername")).setText("maria");
            ((JPasswordField) named(authPanel, "loginPassword")).setText("secret1");
            ((JButton) named(authPanel, "loginSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> authenticated.get() != null);
        assertEquals(new AccountInfo("maria", Role.CUSTOMER), authenticated.get());

        authenticated.set(null);
        edt(() -> {
            ((JTextField) named(authPanel, "loginUsername")).setText("staff1");
            ((JPasswordField) named(authPanel, "loginPassword")).setText("staffpw");
            ((JButton) named(authPanel, "loginSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> authenticated.get() != null);
        assertEquals(new AccountInfo("staff1", Role.PORT_STAFF), authenticated.get());

        authenticated.set(null);
        edt(() -> {
            ((JTextField) named(authPanel, "loginUsername")).setText("admin1");
            ((JPasswordField) named(authPanel, "loginPassword")).setText("adminpw");
            ((JButton) named(authPanel, "loginSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> authenticated.get() != null);
        assertEquals(new AccountInfo("admin1", Role.ADMIN), authenticated.get());
    }

    @Test
    void registrationValidatesInputsAndCreatesCustomer() throws Exception {
        var authPanel = edt(AuthPanel::new);
        var authenticated = new AtomicReference<AccountInfo>();
        var controller = new AuthController(authPanel, accounts, authenticated::set);
        authPanel.onRegister(controller::register);

        edt(() -> {
            controller.openRegister();
            ((JTextField) named(authPanel, "regUsername")).setText("nikos");
            ((JPasswordField) named(authPanel, "regPassword")).setText("secret1");
            ((JPasswordField) named(authPanel, "regConfirmPassword")).setText("different");
            ((JTextField) named(authPanel, "regFullName")).setText("Νίκος");
            ((JTextField) named(authPanel, "regEmail")).setText("nikos@example.com");
            ((JTextField) named(authPanel, "regPhone")).setText("6911111111");
            ((DatePickerField) named(authPanel, "regBirth")).setText("10/05/1990");
            ((JButton) named(authPanel, "registerSubmit")).doClick(0);
            return null;
        });
        assertTrue(edt(() -> ((JLabel) named(authPanel, "authStatus")).getText()).contains("δεν ταιριάζουν"));
        assertNull(authenticated.get());

        edt(() -> {
            ((JPasswordField) named(authPanel, "regConfirmPassword")).setText("secret1");
            ((JComboBox<?>) named(authPanel, "regChannel")).setSelectedItem(ChannelType.SMS);
            ((JButton) named(authPanel, "registerSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> authenticated.get() != null);
        assertEquals(new AccountInfo("nikos", Role.CUSTOMER), authenticated.get());
        assertTrue(daos.getUserDAO().findById("nikos").isPresent());

        authenticated.set(null);
        edt(() -> {
            ((JTextField) named(authPanel, "regUsername")).setText("maria");
            ((JPasswordField) named(authPanel, "regPassword")).setText("secret1");
            ((JPasswordField) named(authPanel, "regConfirmPassword")).setText("secret1");
            ((JButton) named(authPanel, "registerSubmit")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JLabel) named(authPanel, "authStatus")).getText().contains("χρησιμοποιείται")));
        assertNull(authenticated.get());
    }

    @Test
    void profilePanelUpdatesContactDetailsAndPaymentMethods() throws Exception {
        session = "maria";
        var profilePanel = edt(ProfilePanel::new);
        var controller = new ProfileController(profilePanel, accounts);
        profilePanel.onRefresh(controller::refresh);
        profilePanel.onSaveProfile(controller::updateProfile);
        profilePanel.onSavePaymentMethod(controller::savePaymentMethod);
        profilePanel.onRemovePaymentMethod(controller::removePaymentMethod);

        edt(() -> {
            controller.open();
            return null;
        });
        waitUntil(() -> edt(() -> ((JTextField) named(profilePanel, "profileFullName")).getText().equals("Μαρία Παπά")));

        edt(() -> {
            ((JTextField) named(profilePanel, "profileFullName")).setText("Μαρία Ενημερωμένη");
            ((JTextField) named(profilePanel, "profileEmail")).setText("new@example.com");
            ((JComboBox<?>) named(profilePanel, "profileChannel")).setSelectedItem(ChannelType.IN_APP);
            ((JButton) named(profilePanel, "saveProfileButton")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JLabel) named(profilePanel, "profileStatus")).getText().contains("ενημερώθηκε")));
        assertEquals("Μαρία Ενημερωμένη", accounts.profile().fullName());
        assertEquals("new@example.com", accounts.profile().email());
        assertEquals(ChannelType.IN_APP, accounts.profile().notificationChannel());

        edt(() -> {
            ((JComboBox<?>) named(profilePanel, "paymentMethodType")).setSelectedItem(PaymentMethodType.CARD);
            ((JTextField) named(profilePanel, "paymentMethodDetails")).setText("•••• 4321");
            ((JCheckBox) named(profilePanel, "paymentMethodDefault")).setSelected(true);
            ((JButton) named(profilePanel, "savePaymentMethodButton")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JTable) named(profilePanel, "paymentMethodsTable")).getRowCount() == 1));
        assertEquals("•••• 4321", accounts.profile().paymentMethods().get(0).details());

        edt(() -> {
            ((JTable) named(profilePanel, "paymentMethodsTable")).setRowSelectionInterval(0, 0);
            ((JButton) named(profilePanel, "removePaymentMethodButton")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JTable) named(profilePanel, "paymentMethodsTable")).getRowCount() == 0));
        assertTrue(accounts.profile().paymentMethods().isEmpty());

        edt(() -> {
            controller.close();
            return null;
        });
        assertEquals("", edt(() -> ((JTextField) named(profilePanel, "profileFullName")).getText()));
    }

    @Test
    void closingProfileDuringMutationDoesNotLeavePanelLocked() throws Exception {
        session = "maria";
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        AccountService slowAccounts = new AccountService() {
            @Override
            public AccountInfo register(RegistrationRequest request) throws AccountException {
                return accounts.register(request);
            }

            @Override
            public AccountInfo login(String username, String password) throws AccountException {
                return accounts.login(username, password);
            }

            @Override
            public Profile profile() throws AccountException {
                return accounts.profile();
            }

            @Override
            public Profile updateProfile(ProfileUpdate update) throws AccountException {
                started.countDown();
                try {
                    release.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return accounts.updateProfile(update);
            }

            @Override
            public Profile savePaymentMethod(PaymentMethodType type, String details, boolean makeDefault)
                    throws AccountException {
                return accounts.savePaymentMethod(type, details, makeDefault);
            }

            @Override
            public Profile changePassword(String current, String next) throws AccountException {
                return accounts.changePassword(current, next);
            }

            @Override
            public Profile removePaymentMethod(PaymentMethodType type) throws AccountException {
                return accounts.removePaymentMethod(type);
            }
        };

        var profilePanel = edt(ProfilePanel::new);
        var controller = new ProfileController(profilePanel, slowAccounts);
        edt(() -> {
            controller.updateProfile(new AccountService.ProfileUpdate(
                    "Μαρία Νέα", "maria@example.com", "6900000000", "ΑΦΜ", ChannelType.EMAIL));
            return null;
        });
        assertTrue(started.await(2, TimeUnit.SECONDS));
        edt(() -> {
            controller.close();
            return null;
        });
        release.countDown();
        waitUntil(() -> !edt(controller::isMutating));
        assertTrue(edt(() -> named(profilePanel, "saveProfileButton").isEnabled()));
    }

    @Test
    void notificationsPanelDisplaysHistoryEmptyStateAndErrors() throws Exception {
        session = "maria";
        var maria = (Customer) daos.getUserDAO().findById("maria").orElseThrow();
        var n1 = new Notification("N1", ChannelType.EMAIL, "Παλιά ειδοποίηση", NotificationStatus.SENT);
        n1.setSentAt(LocalDateTime.of(2027, 7, 5, 9, 0));
        n1.setCustomer(maria);
        var n2 = new Notification("N2", ChannelType.IN_APP, "Νεότερη ειδοποίηση", NotificationStatus.SENT);
        n2.setSentAt(LocalDateTime.of(2027, 7, 5, 11, 0));
        n2.setCustomer(maria);

        var panel = edt(NotificationsPanel::new);
        var controller = new NotificationsController(panel, notificationService);
        panel.onRefresh(controller::refresh);

        edt(() -> {
            controller.open();
            return null;
        });
        waitUntil(() -> edt(() -> ((JTable) named(panel, "notificationsTable")).getRowCount() == 2));
        assertTrue(edt(() -> ((JTable) named(panel, "notificationsTable")).getValueAt(0, 4).toString()
                .contains("Νεότερη ειδοποίηση")));
        assertTrue(edt(() -> ((JTextArea) named(panel, "notificationDetail")).getText().contains("Νεότερη ειδοποίηση")));

        edt(() -> {
            ((JTable) named(panel, "notificationsTable")).setRowSelectionInterval(1, 1);
            return null;
        });
        assertTrue(edt(() -> ((JTextArea) named(panel, "notificationDetail")).getText().contains("Παλιά ειδοποίηση")));

        edt(() -> {
            ((JTable) named(panel, "notificationsTable")).clearSelection();
            return null;
        });
        assertTrue(edt(() -> ((JTextArea) named(panel, "notificationDetail")).getText().contains("Επιλέξτε ειδοποίηση")));

        session = null;
        edt(() -> {
            ((JButton) named(panel, "notificationsRefresh")).doClick(0);
            return null;
        });
        waitUntil(() -> edt(() -> ((JTable) named(panel, "notificationsTable")).getRowCount() == 0));
        assertTrue(edt(() -> ((JLabel) named(panel, "notificationsStatus")).getText()).contains("Δεν υπάρχουν"));

        NotificationQueryService failingService = () -> {
            throw new IllegalStateException("Βάση εκτός λειτουργίας");
        };
        var failingPanel = edt(NotificationsPanel::new);
        var failingController = new NotificationsController(failingPanel, failingService);
        edt(() -> {
            failingController.open();
            return null;
        });
        waitUntil(() -> edt(() -> ((JLabel) named(failingPanel, "notificationsStatus")).getText().contains("Αποτυχία")));
        assertTrue(edt(() -> ((JLabel) named(failingPanel, "notificationsStatus")).getText()
                .contains("Βάση εκτός λειτουργίας")));
        assertEquals(0, edt(() -> ((JTable) named(failingPanel, "notificationsTable")).getRowCount()));
    }

    @Test
    void bookingControllerNullCustomerRemainsUnambiguous() throws Exception {
        BookingPanel bookingPanel = edt(BookingPanel::new);
        BookingService stubBookings = (BookingService) java.lang.reflect.Proxy.newProxyInstance(
                BookingService.class.getClassLoader(),
                new Class<?>[] { BookingService.class },
                (proxy, method, args) -> {
                    throw new UnsupportedOperationException();
                });
        assertNotNull(new BookingController(bookingPanel, stubBookings,
                (BookingController.PendingReleaser) null, code -> "R1", null));
        assertNotNull(BookingController.withCustomerSupplier(bookingPanel, stubBookings, null, code -> "R1",
                () -> session));
    }

    private static <T> T edt(Callable<T> task) throws Exception {
        var future = new FutureTask<>(task);
        SwingUtilities.invokeAndWait(future);
        return future.get();
    }

    private static void waitUntil(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (System.nanoTime() < deadline) {
            if (Boolean.TRUE.equals(condition.call())) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("Timed out waiting for SwingWorker completion");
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
