package gr.tuc.tuclines.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import gr.tuc.tuclines.interfaces.AccountException;
import gr.tuc.tuclines.interfaces.AccountException.Reason;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethod;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.model.users.User;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Εγγραφή, σύνδεση και προφίλ πελάτη (UC-05, UC-06, UC-02).
 *
 * <p>Παραδοχές: ο κωδικός έχει τουλάχιστον {@value #MIN_PASSWORD_LENGTH} χαρακτήρες και αποθηκεύεται όπως
 * δίνεται (το μοντέλο {@code User} έχει απλό πεδίο password, και η εφαρμογή είναι εκπαιδευτική).
 * Το όνομα του συνδεδεμένου χρήστη δίνεται από τη συνεδρία, π.χ. {@code session::username}.</p>
 */
public class AccountServiceImpl implements AccountService {

    static final int MIN_PASSWORD_LENGTH = 6;
    static final int MIN_AGE = 18;              // BR-006: μόνο ενήλικες έχουν λογαριασμό
    // Απλός έλεγχος μορφής: κάτι@κάτι.κάτι χωρίς κενά.
    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final UserDAO users;
    private final Supplier<String> currentUsername;

    public AccountServiceImpl(UserDAO users, Supplier<String> currentUsername) {
        this.users = Objects.requireNonNull(users, "users");
        this.currentUsername = Objects.requireNonNull(currentUsername, "currentUsername");
    }

    @Override
    public synchronized AccountInfo register(RegistrationRequest request) throws AccountException {
        if (request == null || isBlank(request.username()) || isBlank(request.password())) {
            throw invalid("Συμπλήρωσε όνομα χρήστη και κωδικό.");
        }
        if (hasAnySpace(request.username())) {
            throw invalid("Το όνομα χρήστη δεν μπορεί να περιέχει κενά.");
        }
        checkPasswordLength(request.password());
        checkContactDetails(request.fullName(), request.email(), request.phone(), request.notificationChannel());
        checkAdult(request.dateOfBirth());
        if (users.findById(request.username()).isPresent() || isReservedStaffName(request.username())) {
            throw new AccountException("Το όνομα χρήστη χρησιμοποιείται ήδη.", Reason.USERNAME_TAKEN);
        }
        Customer customer = new Customer(request.username(), request.password(), request.fullName(),
                request.email(), request.phone(), null, request.notificationChannel());
        customer.setDateOfBirth(request.dateOfBirth());
        users.save(customer.getUsername(), customer);
        return new AccountInfo(customer.getUsername(), Role.CUSTOMER);
    }

    /**
     * Τα ονόματα admin, port-staff και port-staff-* κρατούνται για τους λογαριασμούς προσωπικού
     * που δημιουργεί η εφαρμογή στην εκκίνηση· ένας πελάτης δεν μπορεί να τα πάρει πρώτος.
     */
    public static boolean isReservedStaffName(String username) {
        String name = username.strip().toLowerCase(java.util.Locale.ROOT);
        return name.equals("admin") || name.equals("port-staff") || name.startsWith("port-staff-");
    }

    @Override
    public synchronized AccountInfo login(String username, String password) throws AccountException {
        User user = isBlank(username) ? null : users.findById(username).orElse(null);
        if (user == null || password == null || !password.equals(user.getPassword())) {
            throw new AccountException("Λάθος όνομα χρήστη ή κωδικός.", Reason.BAD_CREDENTIALS);
        }
        return new AccountInfo(user.getUsername(), roleOf(user));
    }

    @Override
    public synchronized Profile profile() throws AccountException {
        return profileOf(currentCustomer());
    }

    @Override
    public synchronized Profile updateProfile(ProfileUpdate update) throws AccountException {
        Customer customer = currentCustomer();
        if (update == null) {
            throw invalid("Λείπουν τα στοιχεία του προφίλ.");
        }
        checkContactDetails(update.fullName(), update.email(), update.phone(), update.notificationChannel());
        String prevFullName = customer.getFullName();
        String prevEmail = customer.getEmail();
        String prevPhone = customer.getPhone();
        String prevBillingDetails = customer.getBillingDetails();
        ChannelType prevChannel = customer.getNotificationChannel();
        customer.setFullName(update.fullName());
        customer.setEmail(update.email());
        customer.setPhone(update.phone());
        customer.setBillingDetails(update.billingDetails());
        customer.setNotificationChannel(update.notificationChannel());
        try {
            users.save(customer.getUsername(), customer);
        } catch (RuntimeException | Error e) {
            customer.setFullName(prevFullName);
            customer.setEmail(prevEmail);
            customer.setPhone(prevPhone);
            customer.setBillingDetails(prevBillingDetails);
            customer.setNotificationChannel(prevChannel);
            throw e;
        }
        return profileOf(customer);
    }

    @Override
    public synchronized Profile changePassword(String currentPassword, String newPassword) throws AccountException {
        Customer customer = currentCustomer();
        String previous = customer.getPassword();
        if (!Objects.equals(previous, currentPassword)) {
            throw new AccountException("Ο τρέχων κωδικός δεν είναι σωστός.", Reason.BAD_CREDENTIALS);
        }
        checkPasswordLength(newPassword);
        customer.setPassword(newPassword);
        try {
            users.save(customer.getUsername(), customer);
        } catch (RuntimeException | Error e) {
            customer.setPassword(previous);     // αν η αποθήκευση αποτύχει, ισχύει ο παλιός κωδικός
            throw e;
        }
        return profileOf(customer);
    }

    @Override
    public synchronized Profile savePaymentMethod(PaymentMethodType type, String details, boolean makeDefault)
            throws AccountException {
        Customer customer = currentCustomer();
        if (type == null || isBlank(details)) {
            throw invalid("Συμπλήρωσε τον τύπο και τα στοιχεία της μεθόδου πληρωμής.");
        }
        String safeDetails = type == PaymentMethodType.CARD ? lastFourDigits(details) : details;
        PaymentMethod method = find(customer, type);
        boolean added = method == null;
        String prevDetails = added ? null : method.getDetails();
        Map<PaymentMethod, Boolean> prevDefaults = new IdentityHashMap<>();
        for (PaymentMethod existing : customer.getPaymentMethods()) {
            prevDefaults.put(existing, existing.getIsDefault());
        }
        if (added) {
            // Η πρώτη μέθοδος γίνεται αυτόματα προεπιλεγμένη.
            method = new PaymentMethod(type, safeDetails, makeDefault || customer.getPaymentMethods().isEmpty());
            customer.addPaymentMethod(method);
        } else {
            method.setDetails(safeDetails);
        }
        if (makeDefault) {
            for (PaymentMethod other : customer.getPaymentMethods()) {
                other.setIsDefault(other == method);        // μία προεπιλεγμένη κάθε φορά
            }
        }
        try {
            users.save(customer.getUsername(), customer);
        } catch (RuntimeException | Error e) {
            if (added) {
                customer.removePaymentMethod(method);
            } else {
                method.setDetails(prevDetails);
            }
            for (Map.Entry<PaymentMethod, Boolean> entry : prevDefaults.entrySet()) {
                entry.getKey().setIsDefault(entry.getValue());
            }
            throw e;
        }
        return profileOf(customer);
    }

    @Override
    public synchronized Profile removePaymentMethod(PaymentMethodType type) throws AccountException {
        Customer customer = currentCustomer();
        PaymentMethod method = type == null ? null : find(customer, type);
        if (method != null) {
            List<PaymentMethod> prevOrder = new ArrayList<>(customer.getPaymentMethods());
            Map<PaymentMethod, Boolean> prevDefaults = new IdentityHashMap<>();
            for (PaymentMethod existing : prevOrder) {
                prevDefaults.put(existing, existing.getIsDefault());
            }
            customer.removePaymentMethod(method);
            List<PaymentMethod> left = customer.getPaymentMethods();
            if (Boolean.TRUE.equals(method.getIsDefault()) && !left.isEmpty()) {
                left.get(0).setIsDefault(true);             // να υπάρχει πάντα προεπιλογή
            }
            try {
                users.save(customer.getUsername(), customer);
            } catch (RuntimeException | Error e) {
                for (PaymentMethod remaining : new ArrayList<>(customer.getPaymentMethods())) {
                    customer.removePaymentMethod(remaining);
                }
                for (PaymentMethod original : prevOrder) {
                    customer.addPaymentMethod(original);
                }
                for (Map.Entry<PaymentMethod, Boolean> entry : prevDefaults.entrySet()) {
                    entry.getKey().setIsDefault(entry.getValue());
                }
                throw e;
            }
        }
        return profileOf(customer);
    }

    // ---------------- βοηθητικά ----------------

    private Customer currentCustomer() throws AccountException {
        String username = currentUsername.get();
        User user = isBlank(username) ? null : users.findById(username).orElse(null);
        if (!(user instanceof Customer)) {
            throw new AccountException("Δεν υπάρχει συνδεδεμένος πελάτης.", Reason.NOT_LOGGED_IN);
        }
        return (Customer) user;
    }

    private static Role roleOf(User user) {
        if (user instanceof Admin) {
            return Role.ADMIN;
        }
        if (user instanceof PortStaff) {
            return Role.PORT_STAFF;
        }
        if (user instanceof Customer) {
            return Role.CUSTOMER;
        }
        throw new IllegalStateException("Άγνωστος τύπος χρήστη: " + user.getClass().getSimpleName());
    }

    private static PaymentMethod find(Customer customer, PaymentMethodType type) {
        for (PaymentMethod method : customer.getPaymentMethods()) {
            if (method.getMethodType() == type) {
                return method;
            }
        }
        return null;
    }

    private static Profile profileOf(Customer customer) {
        return new Profile(customer.getUsername(), customer.getFullName(), customer.getEmail(),
                customer.getPhone(), customer.getBillingDetails(), customer.getNotificationChannel(),
                views(customer.getPaymentMethods()));
    }

    private static List<PaymentMethodView> views(List<PaymentMethod> methods) {
        List<PaymentMethodView> views = new ArrayList<>();
        for (PaymentMethod method : methods) {
            views.add(new PaymentMethodView(method.getMethodType(), method.getDetails(),
                    Boolean.TRUE.equals(method.getIsDefault())));
        }
        return List.copyOf(views);
    }

    /** Ονοματεπώνυμο, κινητό και κανάλι ειδοποιήσεων είναι υποχρεωτικά (συνέντευξη)· το email πρέπει να μοιάζει με email. */
    private static void checkContactDetails(String fullName, String email, String phone,
            ChannelType channel) throws AccountException {
        if (isBlank(fullName) || isBlank(phone) || channel == null) {
            throw invalid("Συμπλήρωσε ονοματεπώνυμο, κινητό και προτίμηση ειδοποιήσεων.");
        }
        if (isBlank(email) || !EMAIL.matcher(email).matches()) {
            throw invalid("Το email δεν είναι έγκυρο.");
        }
    }

    private static void checkPasswordLength(String password) throws AccountException {
        if (isBlank(password) || password.length() < MIN_PASSWORD_LENGTH) {
            throw invalid("Ο κωδικός πρέπει να έχει τουλάχιστον " + MIN_PASSWORD_LENGTH + " χαρακτήρες.");
        }
    }

    /** Η ηλικία μετράται με το κοινό ρολόι της εφαρμογής ({@link SystemClock}). */
    private static void checkAdult(LocalDate dateOfBirth) throws AccountException {
        if (dateOfBirth == null) {
            throw invalid("Συμπλήρωσε την ημερομηνία γέννησης.");
        }
        LocalDate today = SystemClock.getInstance().now().toLocalDate();
        if (dateOfBirth.plusYears(MIN_AGE).isAfter(today)) {
            throw invalid("Λογαριασμό μπορεί να δημιουργήσει μόνο ενήλικας (" + MIN_AGE + " ετών και άνω).");
        }
    }

    /**
     * Κρατά μόνο τα 4 τελευταία ψηφία μιας κάρτας, π.χ. «4242 4242 4242 4242» → «•••• 4242».
     * Δέχεται ολόκληρο αριθμό (13 έως 19 ψηφία) ή μόνο τα 4 τελευταία· οτιδήποτε άλλο απορρίπτεται,
     * ώστε να μην αποθηκευτεί κατά λάθος ημερομηνία λήξης ή CVV.
     */
    private static String lastFourDigits(String details) throws AccountException {
        String digits = details.replaceAll("[\\s*•-]", "");        // κενά, παύλες και σύμβολα απόκρυψης
        if (!digits.matches("[0-9]{4}|[0-9]{13,19}")) {
            throw invalid("Δώσε τον αριθμό της κάρτας ή μόνο τα 4 τελευταία ψηφία.");
        }
        return "•••• " + digits.substring(digits.length() - 4);
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }

    private static boolean hasAnySpace(String text) {
        return text.codePoints().anyMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp));
    }

    private static AccountException invalid(String message) {
        return new AccountException(message, Reason.INVALID_DETAILS);
    }
}
