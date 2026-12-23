package gr.tuc.tuclines;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.importer.ImportReport;
import gr.tuc.tuclines.importer.LegacyImporter;
import gr.tuc.tuclines.integration.MockServices;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.AgencyDAO;
import gr.tuc.tuclines.interfaces.BookingQueryService;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.TripSearchService;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.operations.WeatherProvider;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.model.users.User;
import gr.tuc.tuclines.notification.SimulatedChannel;
import gr.tuc.tuclines.notification.TripNotifier;
import gr.tuc.tuclines.policy.ArrivalOrderPolicy;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.policy.StandardWeatherPolicy;
import gr.tuc.tuclines.service.AccountServiceImpl;
import gr.tuc.tuclines.service.AgencyRequestService;
import gr.tuc.tuclines.service.BookingLifecycleService;
import gr.tuc.tuclines.service.BookingQueryServiceImpl;
import gr.tuc.tuclines.service.NotificationQueryServiceImpl;
import gr.tuc.tuclines.service.SalesEventReporter;
import gr.tuc.tuclines.service.TariffPricingService;
import gr.tuc.tuclines.service.TimetableGenerator;
import gr.tuc.tuclines.service.TripInventoryService;
import gr.tuc.tuclines.service.TripSearchServiceImpl;
import gr.tuc.tuclines.service.WeatherDisruptionService;
import gr.tuc.tuclines.service.stub.StubPaymentService;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Στήνει όλη την εφαρμογή σε ένα σημείο: δεδομένα, υπηρεσίες και προσομοίωση. Το GUI παίρνει
 * από εδώ ό,τι χρειάζεται (π.χ. {@code context.search}, {@code context.bookings}) αντί για τα stubs.
 *
 * <ol>
 *   <li>Τα δεδομένα γράφονται σε JSON στον φάκελο αποθήκευσης. Την πρώτη φορά (άδειος φάκελος)
 *       εισάγονται τα .DAT του παλιού συστήματος.</li>
 *   <li>Τα δρομολόγια της περιόδου επίδειξης δημιουργούνται από τα πρότυπα (TimetableGenerator).</li>
 *   <li>Οι υπηρεσίες συνδέονται μεταξύ τους με τις κανονικές πολιτικές (Strategy).</li>
 *   <li>Αν υπάρχει σύνδεση με τον mock server, στήνεται και η προσομοίωση με καιρό,
 *       πρακτορεία και δηλώσεις πωλήσεων· αλλιώς {@link #simulation} είναι {@code null}.</li>
 * </ol>
 */
public final class AppContext {

    /** Η περίοδος του demo: ίδια με τα δρομολόγια του mock server (5–9/7/2027). */
    public static final LocalDate DEMO_FROM = LocalDate.of(2027, 7, 5);
    public static final LocalDate DEMO_TO = LocalDate.of(2027, 7, 9);

    /** Το μικρό πλοίο (Αράδαινα) έχει αυστηρότερο όριο ανέμου (BR-51). */
    public static final Set<String> SMALL_SHIPS = Set.of("ARA");

    /** Κράτηση 5', check-in ανοίγει 3 ώρες πριν και κλείνει 30' πριν. */
    public static final SystemConfig CONFIG = new SystemConfig(5, 3, 30);

    public final DAOFactory daos;
    public final SystemConfig config;
    public final TripSearchService search;
    public final BookingLifecycleService bookings;
    public final BookingQueryService bookingQueries;
    public final AccountService accounts;
    public final NotificationQueryService notifications;
    public final TripInventoryService inventory;
    public final TariffPricingService pricing;
    public final TripNotifier notifier;
    public final WeatherDisruptionService weather;
    public final AgencyRequestService agencyRequests;
    /** {@code null} όταν η εφαρμογή τρέχει χωρίς mock server. */
    public final SimulationRunner simulation;

    private volatile String currentUser;        // ποιος έχει συνδεθεί στο GUI (null: κανείς)

    private AppContext(JsonDAOFactory daos, Function<AgencyDAO, MockServices> connect) {
        MockServices mock = connect == null ? null : connect.apply(daos.getAgencyDAO());
        this.daos = daos;
        this.config = daos.systemConfig().orElseGet(() -> new SystemConfig(5, 3, 30));
        if (mock != null) {
            daos.simulationTime().ifPresent(time -> SystemClock.getInstance().setTime(time));
        }
        inventory = new TripInventoryService(daos.getTripDAO(), config);
        var demoPromo = new DiscountRule("DEMO10", DiscountType.PROMO_PERCENTAGE, BigDecimal.TEN, null);
        pricing = new TariffPricingService(daos.getTripDAO(), Map.of("DEMO10", demoPromo),
                config::getReservationHoldMinutes);
        var payments = mock != null && mock.payments() != null
                ? mock.payments() : new StubPaymentService(SystemClock.getInstance().asClock());
        var refundPolicy = new StandardRefundPolicy(config);
        bookings = new BookingLifecycleService(daos, inventory, pricing, payments, refundPolicy, config);
        search = new TripSearchServiceImpl(daos.getRouteDAO(), daos.getTripDAO());
        bookingQueries = new BookingQueryServiceImpl(this::getCurrentUser, daos.getUserDAO(), daos.getBookingDAO());
        accounts = new AccountServiceImpl(daos.getUserDAO(), this::getCurrentUser);
        notifications = new NotificationQueryServiceImpl(this::getCurrentUser, daos.getUserDAO());

        // Και τα τρία κανάλια της εκφώνησης: οι πελάτες του PELATES.DAT έχουν email.
        notifier = new TripNotifier(daos.getBookingDAO(), daos.getNotificationDAO(), Map.of(
                ChannelType.EMAIL, new SimulatedChannel(),
                ChannelType.SMS, new SimulatedChannel(),
                ChannelType.IN_APP, new SimulatedChannel()));
        notifier.retryUnsent();
        notifier.watch(daos.getTripDAO());      // Observer: κάθε δρομολόγιο ειδοποιεί για τις αλλαγές του
        weather = new WeatherDisruptionService(daos.getTripDAO(), new StandardWeatherPolicy(SMALL_SHIPS, config),
                notifier, bookings, config);
        weather.configurePersistence(daos.weatherState().orElse(null), daos::saveWeatherState);
        weather.configureOutbox(daos.getPendingServiceCallDAO());
        agencyRequests = new AgencyRequestService(daos, inventory, pricing, refundPolicy,
                new ArrivalOrderPolicy());
        bookings.setAgencyNoShowHandler(agencyRequests::creditNoShowPortFees);

        if (mock == null) {
            simulation = null;
        } else {
            simulation = new SimulationRunner(mock.scenarios(), mock.weather(), weather, bookings,
                    daos.getTripDAO(), config, mock.agencies(), agencyRequests);
            simulation.configureOutbox(daos.getPendingServiceCallDAO());
            simulation.setSalesReporter(new SalesEventReporter(daos.getBookingDAO(), mock.agencies(),
                    SalesEvent.Channel.WEB, daos.salesState().orElse(null), daos::saveSalesState));
            simulation.configureCheckpoint(daos.simulationCheckpoint().orElse(null), daos::saveSimulationCheckpoint);
        }
    }

    /**
     * Στήνει την εφαρμογή.
     *
     * @param storage φάκελος των αρχείων JSON (δημιουργείται αν λείπει)
     * @param legacy  φάκελος με τα .DAT για την πρώτη εκκίνηση
     * @param connect σύνδεση με τον mock server, που παίρνει τα πρακτορεία της ίδιας αποθήκης
     *                (π.χ. {@code agencies -> MockServices.connect(url, key, agencies)}),
     *                ή {@code null} για εκτέλεση χωρίς server
     * @throws IllegalStateException αν τα .DAT έχουν σφάλματα (η αναφορά είναι στο μήνυμα)
     */
    public static AppContext create(Path storage, Path legacy, Function<AgencyDAO, MockServices> connect) {
        return new AppContext(load(storage, legacy), connect);
    }

    /** Τα δεδομένα: JSON του φακέλου (ή εισαγωγή των .DAT την πρώτη φορά) και τα δρομολόγια του demo. */
    private static JsonDAOFactory load(Path storage, Path legacy) {
        JsonDAOFactory daos = new JsonDAOFactory(Objects.requireNonNull(storage, "storage"));
        if (daos.getPortDAO().findAll().isEmpty()
                || daos.getShipDAO().findAll().isEmpty()
                || daos.getRouteDAO().findAll().isEmpty()) {
            ImportReport report = new LegacyImporter(daos).importFolder(Objects.requireNonNull(legacy, "legacy"));
            if (!report.succeeded()) {
                throw new IllegalStateException(report.summary());
            }
        }
        new TimetableGenerator(daos.getRouteDAO(), daos.getTripDAO()).createTrips(DEMO_FROM, DEMO_TO);
        return daos;
    }

    /**
     * Όπως το {@link #create}, με ρυθμίσεις από μεταβλητές περιβάλλοντος (βλ. {@code .env.example}):
     * {@code TUC_STORAGE_DIR} (προεπιλογή data/runtime), {@code TUC_MOCK_URL} και {@code TUC_MOCK_API_KEY}.
     * Χωρίς κλειδί η εφαρμογή ανοίγει χωρίς mock server.
     */
    public static AppContext fromEnvironment() {
        Map<String, String> env = mergedEnvironment(Path.of(".env"));
        Path storage = Path.of(envOrDefault(env, "TUC_STORAGE_DIR", "data/runtime"));
        String key = env.get("TUC_MOCK_API_KEY");
        String url = envOrDefault(env, "TUC_MOCK_URL", "http://147.27.70.44:8000");
        String weather = envOrDefault(env, "TUC_WEATHER_PROVIDER", "METEOSUB");
        WeatherProvider provider;
        try {
            provider = WeatherProvider.valueOf(weather.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Μη έγκυρος πάροχος καιρού TUC_WEATHER_PROVIDER: " + weather, invalid);
        }
        Function<AgencyDAO, MockServices> connect = key == null || key.isBlank() ? null
                : agencies -> MockServices.connect(url, key.strip(), agencies, provider);
        var daos = load(storage, Path.of("data/demo/legacy"));
        var context = new AppContext(daos, connect);
        context.configureLocalRoles(env.get("TUC_ADMIN_PASSWORD"), env.get("TUC_PORT_STAFF_PASSWORD"));
        return context;
    }

    static Path storagePath() {
        Map<String, String> env = mergedEnvironment(Path.of(".env"));
        return Path.of(envOrDefault(env, "TUC_STORAGE_DIR", "data/runtime"));
    }

    static Map<String, String> mergedEnvironment(Path dotEnv) {
        var merged = new java.util.LinkedHashMap<String, String>();
        if (dotEnv != null && java.nio.file.Files.isRegularFile(dotEnv)) {
            try {
                for (String rawLine : java.nio.file.Files.readAllLines(dotEnv, java.nio.charset.StandardCharsets.UTF_8)) {
                    String line = rawLine.strip();
                    if (line.isEmpty() || line.startsWith("#")) {
                        continue;
                    }
                    int eq = line.indexOf('=');
                    if (eq <= 0) {
                        continue;
                    }
                    String name = line.substring(0, eq).strip();
                    String value = line.substring(eq + 1).strip();
                    if ((value.startsWith("\"") && value.endsWith("\""))
                            || (value.startsWith("'") && value.endsWith("'"))) {
                        if (value.length() >= 2) {
                            value = value.substring(1, value.length() - 1);
                        }
                    }
                    merged.put(name, value);
                }
            } catch (java.io.IOException ignored) {
                // Αν το .env δεν διαβάζεται, συνεχίζουμε με τις μεταβλητές συστήματος.
            }
        }
        merged.putAll(System.getenv());
        return merged;
    }

    private static String envOrDefault(Map<String, String> env, String key, String fallback) {
        String value = env.get(key);
        return value == null || value.isBlank() ? fallback : value.strip();
    }

    private void configureLocalRoles(String adminPassword, String staffPassword) {
        if (adminPassword != null && !adminPassword.isBlank()) {
            saveStaff("admin", adminPassword, Admin.class, () -> new Admin("admin", adminPassword, "ADM-01"));
        }
        if (staffPassword != null && !staffPassword.isBlank()) {
            var ports = daos.getPortDAO().findAll();
            ports.stream().findFirst().ifPresent(port -> saveStaff("port-staff", staffPassword, PortStaff.class,
                    () -> new PortStaff("port-staff", staffPassword, "PS-01", port)));
            for (var port : ports) {
                String username = "port-staff-" + port.getPortCode().toLowerCase(Locale.ROOT);
                saveStaff(username, staffPassword, PortStaff.class,
                        () -> new PortStaff(username, staffPassword, "PS-" + port.getPortCode(), port));
            }
        }
    }

    /**
     * Δημιουργεί τον λογαριασμό προσωπικού αν λείπει (ή αν το όνομα το έχει άλλος ρόλος) και αλλιώς
     * ενημερώνει μόνο τον κωδικό, ώστε μια αλλαγή στο .env να ισχύει και σε υπάρχοντα δεδομένα.
     */
    private void saveStaff(String username, String password, Class<? extends User> role,
            java.util.function.Supplier<User> create) {
        var users = daos.getUserDAO();
        User existing = users.findById(username).orElse(null);
        if (role.isInstance(existing)) {
            existing.setPassword(password);
            users.save(username, existing);
        } else {
            users.save(username, create.get());
        }
    }

    /** Ο χρήστης που συνδέθηκε στο GUI (μετά από {@code accounts.login}). */
    public String getCurrentUser() {
        return currentUser;
    }

    /** Το GUI το καλεί μετά από επιτυχή σύνδεση, και με {@code null} στην αποσύνδεση. */
    public void setCurrentUser(String username) {
        this.currentUser = username;
    }
}
