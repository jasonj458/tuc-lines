package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.AccountException;
import gr.tuc.tuclines.interfaces.AccountException.Reason;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.AccountService.AccountInfo;
import gr.tuc.tuclines.interfaces.AccountService.PaymentMethodView;
import gr.tuc.tuclines.interfaces.AccountService.Profile;
import gr.tuc.tuclines.interfaces.AccountService.ProfileUpdate;
import gr.tuc.tuclines.interfaces.AccountService.RegistrationRequest;
import gr.tuc.tuclines.interfaces.AccountService.Role;
import gr.tuc.tuclines.interfaces.NotificationQueryService.NotificationView;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.NotificationStatus;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;

/** #41: εγγραφή, σύνδεση, προφίλ και ιστορικό ειδοποιήσεων. */
class AccountServicesTest {

    private InMemoryDAOFactory daos;
    private String session;                 // το όνομα του συνδεδεμένου χρήστη, όπως θα το έδινε η συνεδρία
    private AccountService accounts;
    private NotificationQueryServiceImpl history;

    @BeforeEach
    void setUp() {
        daos = new InMemoryDAOFactory();
        session = null;
        accounts = new AccountServiceImpl(daos.getUserDAO(), () -> session);
        history = new NotificationQueryServiceImpl(() -> session, daos.getUserDAO());
    }

    private static RegistrationRequest registration(String username) {
        return new RegistrationRequest(username, "secret1", "Μαρία Παπά", "maria@example.com", "6900000000",
                ChannelType.EMAIL,
                        LocalDate.of(1990, 1, 1));
    }

    // ---------------- εγγραφή και σύνδεση ----------------

    @Test
    void registeredCustomerCanLogIn() throws Exception {
        AccountInfo created = accounts.register(registration("maria"));
        AccountInfo loggedIn = accounts.login("maria", "secret1");

        assertEquals(new AccountInfo("maria", Role.CUSTOMER), created);
        assertEquals(created, loggedIn);
        Customer stored = (Customer) daos.getUserDAO().findById("maria").orElseThrow();
        assertEquals(ChannelType.EMAIL, stored.getNotificationChannel());
    }

    @Test
    void duplicateUsernameIsRejected() throws Exception {
        accounts.register(registration("maria"));

        AccountException failure = assertThrows(AccountException.class, () -> accounts.register(registration("maria")));

        assertEquals(Reason.USERNAME_TAKEN, failure.reason());
    }

    @Test
    void staffUsernamesAreReservedForStaffAccounts() {
        for (String name : List.of("admin", "Admin", "port-staff", "port-staff-chq")) {
            AccountException failure = assertThrows(AccountException.class, () -> accounts.register(registration(name)));
            assertEquals(Reason.USERNAME_TAKEN, failure.reason());
        }
    }

    @Test
    void invalidRegistrationsAreRejected() {
        List<RegistrationRequest> bad = List.of(
                new RegistrationRequest("", "secret1", "Μαρία", "m@x.gr", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "123", "Μαρία", "m@x.gr", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),       // κοντός κωδικός
                new RegistrationRequest("m", "secret1", " ", "m@x.gr", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "χωρίς-παπάκι", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "@", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "a@b", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "a b@c.gr", "69", ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "m@x.gr", null, ChannelType.SMS,
                        LocalDate.of(1990, 1, 1)),
                new RegistrationRequest("m", "secret1", "Μαρία", "m@x.gr", "69", null,
                        LocalDate.of(1990, 1, 1)));
        for (RegistrationRequest request : bad) {
            assertEquals(Reason.INVALID_DETAILS,
                    assertThrows(AccountException.class, () -> accounts.register(request)).reason());
        }
        assertTrue(daos.getUserDAO().findAll().isEmpty());
    }

    @Test
    void wrongPasswordOrUnknownUserGiveTheSameFailure() throws Exception {
        accounts.register(registration("maria"));

        assertEquals(Reason.BAD_CREDENTIALS,
                assertThrows(AccountException.class, () -> accounts.login("maria", "wrong")).reason());
        assertEquals(Reason.BAD_CREDENTIALS,
                assertThrows(AccountException.class, () -> accounts.login("nobody", "secret1")).reason());
        assertEquals(Reason.BAD_CREDENTIALS,
                assertThrows(AccountException.class, () -> accounts.login(null, null)).reason());
    }

    @Test
    void loginReturnsTheRoleOfStaffAndAdmins() throws Exception {
        daos.getUserDAO().save("admin", new Admin("admin", "adminpw", "A1"));
        daos.getUserDAO().save("staff", new PortStaff("staff", "staffpw", "S1",
                new Port("CHQ", "Σούδα", "Χανιά", java.math.BigDecimal.ONE)));

        assertEquals(Role.ADMIN, accounts.login("admin", "adminpw").role());
        assertEquals(Role.PORT_STAFF, accounts.login("staff", "staffpw").role());
    }

    // ---------------- προφίλ ----------------

    @Test
    void profileRequiresACustomerSession() throws Exception {
        assertEquals(Reason.NOT_LOGGED_IN, assertThrows(AccountException.class, () -> accounts.profile()).reason());

        daos.getUserDAO().save("admin", new Admin("admin", "adminpw", "A1"));
        session = "admin";
        assertEquals(Reason.NOT_LOGGED_IN, assertThrows(AccountException.class, () -> accounts.profile()).reason());
    }

    @Test
    void customerUpdatesOnlyHisOwnProfile() throws Exception {
        accounts.register(registration("maria"));
        accounts.register(registration("nikos"));
        session = "maria";

        Profile updated = accounts.updateProfile(new ProfileUpdate("Μαρία Νέα", "new@example.com", "6911111111",
                "ΑΦΜ 123", ChannelType.SMS));

        assertEquals("Μαρία Νέα", updated.fullName());
        assertEquals(ChannelType.SMS, accounts.profile().notificationChannel());
        session = "nikos";
        assertEquals("Μαρία Παπά", accounts.profile().fullName());          // ο άλλος λογαριασμός δεν άλλαξε
        assertThrows(AccountException.class, () -> accounts.updateProfile(
                new ProfileUpdate("Νίκος", "bad", "69", null, ChannelType.EMAIL)));
        assertEquals("Μαρία Παπά", accounts.profile().fullName());
    }

    @Test
    void paymentMethodsKeepExactlyOneDefault() throws Exception {
        accounts.register(registration("maria"));
        session = "maria";

        Profile first = accounts.savePaymentMethod(PaymentMethodType.CARD, "**** 1111", false);
        assertTrue(first.paymentMethods().get(0).isDefault());          // η πρώτη γίνεται προεπιλογή

        Profile second = accounts.savePaymentMethod(PaymentMethodType.IRIS, "maria@iris", true);
        assertEquals(2, second.paymentMethods().size());
        assertEquals(1, second.paymentMethods().stream().filter(PaymentMethodView::isDefault).count());
        assertEquals(PaymentMethodType.IRIS, second.paymentMethods().stream()
                .filter(PaymentMethodView::isDefault).findFirst().orElseThrow().type());

        Profile changed = accounts.savePaymentMethod(PaymentMethodType.CARD, "**** 2222", false);
        assertEquals(2, changed.paymentMethods().size());                  // αλλαγή στοιχείων, όχι δεύτερη κάρτα

        Profile removed = accounts.removePaymentMethod(PaymentMethodType.IRIS);   // έφυγε η προεπιλεγμένη
        assertEquals(1, removed.paymentMethods().size());
        assertTrue(removed.paymentMethods().get(0).isDefault());
        assertEquals(Reason.INVALID_DETAILS, assertThrows(AccountException.class,
                () -> accounts.savePaymentMethod(PaymentMethodType.CARD, " ", false)).reason());
    }

    // ---------------- ιστορικό ειδοποιήσεων ----------------

    private void notify(String username, String id, LocalDateTime sentAt) {
        Customer customer = (Customer) daos.getUserDAO().findById(username).orElseThrow();
        Notification notification = new Notification(id, ChannelType.IN_APP, "μήνυμα " + id,
                sentAt == null ? NotificationStatus.PENDING : NotificationStatus.SENT);
        notification.setSentAt(sentAt);
        notification.setCustomer(customer);
        daos.getNotificationDAO().save(id, notification);
    }

    @Test
    void historyHasOnlyMyNotificationsNewestFirst() throws Exception {
        accounts.register(registration("maria"));
        accounts.register(registration("nikos"));
        notify("maria", "N1", LocalDateTime.of(2027, 7, 5, 9, 0));
        notify("maria", "N2", LocalDateTime.of(2027, 7, 5, 11, 0));
        notify("nikos", "N3", LocalDateTime.of(2027, 7, 5, 10, 0));
        notify("maria", "N4", null);                                        // σε αναμονή

        session = "maria";
        List<String> ids = history.myNotifications().stream().map(NotificationView::id).toList();

        assertEquals(List.of("N4", "N2", "N1"), ids);
        session = "nikos";
        assertEquals(List.of("N3"), history.myNotifications().stream().map(NotificationView::id).toList());
    }

    @Test
    void blankUsernamesGetAccountErrorsInsteadOfCrashing() {
        assertEquals(Reason.BAD_CREDENTIALS,
                assertThrows(AccountException.class, () -> accounts.login("  ", "secret1")).reason());
        session = " ";
        assertEquals(Reason.NOT_LOGGED_IN, assertThrows(AccountException.class, () -> accounts.profile()).reason());
        assertTrue(history.myNotifications().isEmpty());
    }

    @Test
    void historyViewsHideTheTripAndOtherPassengers() throws Exception {
        accounts.register(registration("maria"));
        notify("maria", "N1", LocalDateTime.of(2027, 7, 5, 9, 0));
        Customer maria = (Customer) daos.getUserDAO().findById("maria").orElseThrow();
        maria.getNotifications().get(0).setTrip(ServiceFixtures.daos().getTripDAO().findById("T1").orElseThrow());
        session = "maria";

        NotificationView view = history.myNotifications().get(0);

        assertEquals("T1", view.tripCode());
        assertEquals("μήνυμα N1", view.message());
    }

    @Test
    void historyIsEmptyWithoutACustomerSession() throws Exception {
        accounts.register(registration("maria"));
        notify("maria", "N1", LocalDateTime.of(2027, 7, 5, 9, 0));
        daos.getUserDAO().save("admin", new Admin("admin", "adminpw", "A1"));

        assertTrue(history.myNotifications().isEmpty());                    // δεν υπάρχει συνεδρία
        session = "admin";
        assertTrue(history.myNotifications().isEmpty());                    // ο διαχειριστής δεν έχει ιστορικό
        session = "ghost";
        assertFalse(history.myNotifications().iterator().hasNext());
    }

    @Test
    void profileAndPaymentMethodChangesPersistAcrossJsonDaoReload(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        var firstFactory = new gr.tuc.tuclines.dao.json.JsonDAOFactory(dir);
        String[] active = {null};
        AccountServiceImpl svc1 = new AccountServiceImpl(firstFactory.getUserDAO(), () -> active[0]);
        svc1.register(registration("maria"));
        active[0] = "maria";
        svc1.updateProfile(new AccountService.ProfileUpdate(
                "Μαρία Νέα", "new@example.com", "6999999999", "ΑΦΜ 999", ChannelType.EMAIL));

        var afterProfileFactory = new gr.tuc.tuclines.dao.json.JsonDAOFactory(dir);
        AccountServiceImpl afterProfileSvc = new AccountServiceImpl(afterProfileFactory.getUserDAO(), () -> "maria");
        assertEquals("Μαρία Νέα", afterProfileSvc.profile().fullName());

        svc1.savePaymentMethod(PaymentMethodType.CARD, "•••• 4321", true);

        var reloadedFactory = new gr.tuc.tuclines.dao.json.JsonDAOFactory(dir);
        AccountServiceImpl svc2 = new AccountServiceImpl(reloadedFactory.getUserDAO(), () -> "maria");
        AccountService.Profile reloaded = svc2.profile();
        assertEquals("Μαρία Νέα", reloaded.fullName());
        assertEquals(1, reloaded.paymentMethods().size());
        assertEquals("•••• 4321", reloaded.paymentMethods().get(0).details());

        svc2.removePaymentMethod(PaymentMethodType.CARD);
        var finalFactory = new gr.tuc.tuclines.dao.json.JsonDAOFactory(dir);
        AccountServiceImpl svc3 = new AccountServiceImpl(finalFactory.getUserDAO(), () -> "maria");
        assertTrue(svc3.profile().paymentMethods().isEmpty());
    }

    @Test
    void registerRejectsUnicodeSpacingCharactersInUsername() {
        for (String bad : List.of("\u00A0", "maria\u00A01")) {
            AccountException ex = assertThrows(AccountException.class, () -> accounts.register(registration(bad)));
            assertEquals(Reason.INVALID_DETAILS, ex.reason());
        }
    }

    @Test
    void failedSaveRollsBackProfileAndPaymentMethodMutations() throws Exception {
        UserDAO delegate = daos.getUserDAO();
        boolean[] failSave = {false};
        UserDAO failingDao = new UserDAO() {
            @Override
            public void save(String id, gr.tuc.tuclines.model.users.User entity) {
                if (failSave[0]) {
                    throw new RuntimeException("disk full");
                }
                delegate.save(id, entity);
            }

            @Override
            public Optional<gr.tuc.tuclines.model.users.User> findById(String id) {
                return delegate.findById(id);
            }

            @Override
            public List<gr.tuc.tuclines.model.users.User> findAll() {
                return delegate.findAll();
            }

            @Override
            public void delete(String id) {
                delegate.delete(id);
            }
        };
        AccountServiceImpl guarded = new AccountServiceImpl(failingDao, () -> session);
        guarded.register(registration("maria"));
        session = "maria";
        guarded.savePaymentMethod(PaymentMethodType.CARD, "•••• 1111", true);

        failSave[0] = true;
        assertThrows(RuntimeException.class, () -> guarded.updateProfile(new ProfileUpdate(
                "Άλλο Όνομα", "other@example.com", "6911111111", "ΑΦΜ 1", ChannelType.IN_APP)));
        assertThrows(RuntimeException.class,
                () -> guarded.savePaymentMethod(PaymentMethodType.CARD, "•••• 9999", false));
        assertThrows(RuntimeException.class,
                () -> guarded.savePaymentMethod(PaymentMethodType.IRIS, "6900000000", true));
        assertThrows(RuntimeException.class, () -> guarded.removePaymentMethod(PaymentMethodType.CARD));

        failSave[0] = false;
        Profile current = guarded.profile();
        assertEquals("Μαρία Παπά", current.fullName());
        assertEquals("maria@example.com", current.email());
        assertEquals(1, current.paymentMethods().size());
        assertEquals(PaymentMethodType.CARD, current.paymentMethods().get(0).type());
        assertEquals("•••• 1111", current.paymentMethods().get(0).details());
        assertTrue(current.paymentMethods().get(0).isDefault());
    }

    // ---------------- ηλικία, κωδικός, κάρτα ----------------

    @Test
    void onlyAdultsCanRegister() throws Exception {
        LocalDate today = gr.tuc.tuclines.simulation.SystemClock.getInstance().now().toLocalDate();
        for (LocalDate born : java.util.Arrays.asList(null, today.minusYears(18).plusDays(1), today.plusDays(1))) {
            assertEquals(Reason.INVALID_DETAILS, assertThrows(AccountException.class,
                    () -> accounts.register(new RegistrationRequest("maria", "secret1", "Μαρία", "m@x.gr", "69",
                            ChannelType.SMS, born))).reason());
        }
        LocalDate eighteenToday = today.minusYears(18);
        accounts.register(new RegistrationRequest("maria", "secret1", "Μαρία", "m@x.gr", "69",
                ChannelType.SMS, eighteenToday));
        assertEquals(eighteenToday,
                ((Customer) daos.getUserDAO().findById("maria").orElseThrow()).getDateOfBirth());
    }

    @Test
    void passwordChangeNeedsTheCurrentPassword() throws Exception {
        accounts.register(registration("maria"));
        session = "maria";

        assertEquals(Reason.BAD_CREDENTIALS, assertThrows(AccountException.class,
                () -> accounts.changePassword("wrong", "newsecret")).reason());
        assertEquals(Reason.INVALID_DETAILS, assertThrows(AccountException.class,
                () -> accounts.changePassword("secret1", "123")).reason());
        accounts.login("maria", "secret1");                     // μέχρι εδώ δεν άλλαξε τίποτα

        accounts.changePassword("secret1", "newsecret");

        accounts.login("maria", "newsecret");
        assertThrows(AccountException.class, () -> accounts.login("maria", "secret1"));
    }

    @Test
    void onlyTheLastFourDigitsOfACardAreStored() throws Exception {
        accounts.register(registration("maria"));
        session = "maria";

        for (String typed : List.of("4111 1111 1111 1234", "4111-1111-1111-1234", "4111111111111234", "1234",
                "**** 1234")) {
            Profile saved = accounts.savePaymentMethod(PaymentMethodType.CARD, typed, true);
            assertEquals("•••• 1234", saved.paymentMethods().get(0).details());
        }
        // Με λήξη ή CVV δεν ξέρουμε ποια είναι τα τελευταία ψηφία, οπότε δεν αποθηκεύεται τίποτα.
        for (String typed : List.of("4111111111111234 12/28", "4111111111111234 123 456", "123", "Visa 1234")) {
            assertEquals(Reason.INVALID_DETAILS, assertThrows(AccountException.class,
                    () -> accounts.savePaymentMethod(PaymentMethodType.CARD, typed, true)).reason());
        }
    }
}
