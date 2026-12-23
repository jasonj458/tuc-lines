package gr.tuc.tuclines.importer;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.regex.Pattern;

import gr.tuc.tuclines.dao.json.JsonDAOFactory;
import gr.tuc.tuclines.importer.TucresFile.Row;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.AgencyWallet;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.service.TariffPricingService;

/**
 * Εισαγωγή των 9 αρχείων .DAT του παλιού προγράμματος (TUCRES v2.3) στο μοντέλο.
 *
 * <p><b>Όλα ή τίποτα.</b> Πρώτα διαβάζονται και ελέγχονται όλα τα αρχεία και τα αντικείμενα
 * χτίζονται στη μνήμη. Αν βρεθεί έστω ένα σφάλμα, δεν αποθηκεύεται τίποτα και η αναφορά
 * δείχνει όλα τα σφάλματα μαζί (αρχείο, γραμμή, αιτία). Μόνο αν δεν υπάρχει σφάλμα, όλα
 * αποθηκεύονται μέσω του {@link DAOFactory} (π.χ. σε JSON με το {@link JsonDAOFactory}).</p>
 *
 * <p><b>Σφάλμα</b> είναι ό,τι δεν μπορεί να γίνει σωστό αντικείμενο: λάθος δομή αρχείου,
 * κενό υποχρεωτικό πεδίο, άκυρος αριθμός/ημερομηνία/ώρα, διπλός κωδικός, αναφορά σε
 * λιμάνι/πλοίο/γραμμή που δεν υπάρχει. <b>Προειδοποίηση</b> είναι ασυνέπεια που δεν εμποδίζει
 * την εισαγωγή, π.χ. οι αριθμημένες θέσεις του THESEIS.DAT δεν συμφωνούν με τις χωρητικότητες
 * του PLOIA.DAT ή το τέλος υπηρεσίας του TIMES.DAT διαφέρει από αυτό της εφαρμογής.</p>
 *
 * <p>Αντιστοιχίσεις: κάθε πρότυπο του PROGRAMMA.DAT (π.χ. T101) γίνεται μία {@link Route} με τον
 * ίδιο κωδικό, ώστε τα δρομολόγια να παίρνουν κωδικό {@code T101-20270706} όπως το sailingId της
 * υπηρεσίας πρακτορείων. Κατεύθυνση AB = από LIMANI_A προς LIMANI_B της γραμμής, BA = αντίστροφα.
 * Οι πελάτες μπαίνουν με όνομα χρήστη και αρχικό κωδικό πρόσβασης τον κωδικό τους (π.χ. P00001).</p>
 */
public final class LegacyImporter {

    /** Τα αρχεία, με τη σειρά που διαβάζονται: πρώτα όσα δεν δείχνουν σε άλλα. */
    public static final List<String> FILES = List.of("LIMENES.DAT", "PLOIA.DAT", "THESEIS.DAT",
            "GRAMMES.DAT", "EPOXES.DAT", "TIMES.DAT", "PROGRAMMA.DAT", "PRAKTOREIA.DAT", "PELATES.DAT");

    /** Οι στήλες κάθε αρχείου, όπως τις δίνει η γραμμή 2. */
    private static final Map<String, List<String>> COLUMNS = Map.of(
            "LIMENES.DAT", List.of("KOD", "ONOMA", "NISI", "ENERGO"),
            "PLOIA.DAT", List.of("KOD", "ONOMA", "TYPOS", "KATASTROMA", "THESEIS", "KAMP4", "KAMP2", "IX",
                    "MOTO", "FORTIGA", "SE_YPIRESIA"),
            "THESEIS.DAT", List.of("PLOIO", "KATIGORIA", "ARITHMOS", "KLINES", "KONTA_ANELKYSTIRA"),
            "GRAMMES.DAT", List.of("KOD", "LIMANI_A", "LIMANI_B", "DIARKEIA_LEPTA", "SYNITHES_PLOIO"),
            "EPOXES.DAT", List.of("EPOXI", "APO_HHMM", "EOS_HHMM"),
            "TIMES.DAT", List.of("GRAMMI", "EPOXI", "KATIGORIA", "TIMI_EUR"),
            "PROGRAMMA.DAT", List.of("KOD", "GRAMMI", "KATEYTHYNSI", "PLOIO", "ANAXORISI", "IMERES_DTTPPSK",
                    "APO", "EOS"),
            "PRAKTOREIA.DAT", List.of("KOD", "EPONYMIA", "AFM", "EMAIL", "TILEFONO", "PROMITHEIA_POSOSTO",
                    "ORIO_PISTOSIS"),
            "PELATES.DAT", List.of("KOD", "EPONYMO", "ONOMA", "EMAIL", "KINITO", "IMNIA_GENNISIS",
                    "MONIMOS_KATOIKOS"));

    /** Κατηγορίες του παλιού προγράμματος → δικές μας (πίνακας του ReadMe των mock services). */
    private static final Map<String, SeatCategory> SEAT_CATEGORIES = Map.of(
            "ΚΑΤΑΣΤΡΩΜΑ", SeatCategory.DECK,
            "ΘΕΣΗ", SeatCategory.NUMBERED_SEAT,
            "ΚΑΜΠΙΝΑ2", SeatCategory.CABIN_2_BED,
            "ΚΑΜΠΙΝΑ4", SeatCategory.CABIN_4_BED);
    private static final Map<String, VehicleCategory> VEHICLE_CATEGORIES = Map.of(
            "ΙΧ", VehicleCategory.CAR,
            "ΜΟΤΟ", VehicleCategory.MOTORCYCLE,
            "ΦΟΡΤΗΓΟ", VehicleCategory.TRUCK);
    private static final Map<String, Season> SEASONS = Map.of("ΥΨΗΛΗ", Season.HIGH, "ΧΑΜΗΛΗ", Season.LOW);

    /** Κλίνες ανά κατηγορία του THESEIS.DAT. */
    private static final Map<String, Integer> BEDS = Map.of("ΘΕΣΗ", 1, "ΚΑΜΠΙΝΑ2", 2, "ΚΑΜΠΙΝΑ4", 4);

    /** BR-004: 2 ώρες για συμβατικά πλοία, 1 ώρα για ταχύπλοα. */
    static final Duration CONVENTIONAL_READY_TIME = Duration.ofHours(2);
    static final Duration HIGH_SPEED_READY_TIME = Duration.ofHours(1);

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    /** Γραμμή του GRAMMES.DAT· τα πρότυπα του PROGRAMMA.DAT δείχνουν σε αυτή. */
    private record Line(String code, Port portA, Port portB, Duration duration, String usualShip) {
    }

    /** Τιμή του TIMES.DAT· γίνεται ένα νέο {@link RouteTariff} σε κάθε πρότυπο της γραμμής. */
    private record Price(TariffCategoryType type, String category, Season season, BigDecimal amount) {
    }

    private final DAOFactory target;

    // Η κατάσταση μίας εισαγωγής: ό,τι διαβάστηκε, πριν αποθηκευτεί.
    private final List<String> errors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, Port> ports = new LinkedHashMap<>();
    private final Map<String, Ship> ships = new LinkedHashMap<>();
    private final Set<String> unavailablePorts = new HashSet<>();
    private final Set<String> unavailableShips = new HashSet<>();
    private final Map<String, Line> lines = new LinkedHashMap<>();
    private final Set<Season> seasons = EnumSet.noneOf(Season.class);
    private final Map<String, List<Price>> prices = new HashMap<>();
    private final Map<String, Route> routes = new LinkedHashMap<>();
    private final Map<String, Agency> agencies = new LinkedHashMap<>();
    private final Map<String, Customer> customers = new LinkedHashMap<>();

    /** @param target πού αποθηκεύονται τα δεδομένα αν η εισαγωγή πετύχει */
    public LegacyImporter(DAOFactory target) {
        this.target = Objects.requireNonNull(target, "target");
    }

    /** Εισαγωγή από φάκελο με τα 9 αρχεία (UTF-8), π.χ. {@code data/demo/legacy}. */
    public ImportReport importFolder(Path folder) {
        return importFrom(name -> {
            try {
                return Files.readString(folder.resolve(name), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("δεν βρέθηκε στο " + folder, e);
            }
        });
    }

    /**
     * Εισαγωγή από οποιαδήποτε πηγή: η συνάρτηση δίνει το κείμενο ενός αρχείου από το όνομά
     * του (π.χ. από φάκελο, ή από το {@code getLegacyExport} του mock server).
     */
    public synchronized ImportReport importFrom(Function<String, String> readFile) {
        clear();

        // 1. Δομή κάθε αρχείου. Αν κάποιο αρχείο δεν διαβάζεται, τα υπόλοιπα δεν ελέγχονται,
        //    γιατί δείχνουν σε αυτό (π.χ. χωρίς LIMENES δεν ελέγχονται οι γραμμές).
        Map<String, TucresFile> files = new HashMap<>();
        for (String name : FILES) {
            try {
                String text = readFile.apply(name);
                TucresFile file = TucresFile.parse(name, text == null ? "" : text, COLUMNS.get(name), errors);
                if (file != null) {
                    files.put(name, file);
                }
            } catch (RuntimeException e) {
                errors.add(name + ": δεν διαβάζεται (" + e.getMessage() + ")");
            }
        }
        if (files.size() < FILES.size()) {
            return report(false);
        }

        // 2. Περιεχόμενο, με τη σειρά των σχέσεων.
        readPorts(files.get("LIMENES.DAT").rows());
        readShips(files.get("PLOIA.DAT").rows());
        checkSeats(files.get("THESEIS.DAT").rows());
        readLines(files.get("GRAMMES.DAT").rows());
        readSeasons(files.get("EPOXES.DAT").rows());
        readPrices(files.get("TIMES.DAT").rows());
        readRoutes(files.get("PROGRAMMA.DAT").rows());
        readAgencies(files.get("PRAKTOREIA.DAT").rows());
        readCustomers(files.get("PELATES.DAT").rows());

        // 3. Αποθήκευση μόνο χωρίς σφάλματα (καμία μερική εισαγωγή).
        if (!errors.isEmpty()) {
            return report(false);
        }
        ports.forEach(target.getPortDAO()::save);
        ships.forEach(target.getShipDAO()::save);
        routes.forEach(target.getRouteDAO()::save);
        agencies.forEach(target.getAgencyDAO()::save);
        customers.forEach(target.getUserDAO()::save);
        return report(true);
    }

    // ---------------------------------------------------------------- αρχεία

    private void readPorts(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(ports, required(row, "KOD"));
            String name = required(row, "ONOMA");
            String island = row.get("NISI");                  // κενό για λιμάνι στην ηπειρωτική χώρα
            boolean active = value(row, "ENERGO", TucresFormat::yesNo);
            // Τα .DAT δεν έχουν τέλος λιμένα· μπαίνει 0,00 και το αλλάζει ο διαχειριστής.
            ports.put(code, new Port(code, name, island.isEmpty() ? name : island, BigDecimal.ZERO.setScale(2)));
            if (!active) {
                unavailablePorts.add(code);
                warnings.add(row.where() + ": το λιμάνι " + code + " είναι ανενεργό· οι γραμμές του μπαίνουν ανενεργές");
            }
        });
        warnings.add("LIMENES.DAT: δεν έχει τέλος λιμένα· ορίστηκε 0,00 € σε όλα τα λιμάνια");
    }

    private void readShips(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(ships, required(row, "KOD"));
            String type = row.get("TYPOS").toUpperCase(java.util.Locale.ROOT);
            Duration readyTime = type.contains("ΤΑΧΥΠΛΟΟ") || type.contains("CATAMARAN")
                    ? HIGH_SPEED_READY_TIME : CONVENTIONAL_READY_TIME;
            Ship ship = new Ship(code, required(row, "ONOMA"), readyTime);
            addSeats(ship, SeatCategory.DECK, value(row, "KATASTROMA", TucresFormat::count));
            addSeats(ship, SeatCategory.NUMBERED_SEAT, value(row, "THESEIS", TucresFormat::count));
            addSeats(ship, SeatCategory.CABIN_4_BED, value(row, "KAMP4", TucresFormat::count));
            addSeats(ship, SeatCategory.CABIN_2_BED, value(row, "KAMP2", TucresFormat::count));
            addVehicles(ship, VehicleCategory.CAR, value(row, "IX", TucresFormat::count));
            addVehicles(ship, VehicleCategory.MOTORCYCLE, value(row, "MOTO", TucresFormat::count));
            addVehicles(ship, VehicleCategory.TRUCK, value(row, "FORTIGA", TucresFormat::count));
            boolean inService = value(row, "SE_YPIRESIA", TucresFormat::yesNo);
            if (ship.getSeatCapacities().isEmpty() || ship.getVehicleCapacities().isEmpty()) {
                throw new IllegalArgumentException("το πλοίο χρειάζεται θέσεις επιβατών και χώρο οχημάτων");
            }
            ships.put(code, ship);
            if (!inService) {
                unavailableShips.add(code);
                warnings.add(row.where() + ": το πλοίο " + code + " είναι εκτός υπηρεσίας· οι γραμμές του μπαίνουν ανενεργές");
            }
        });
    }

    /**
     * Το THESEIS.DAT έχει μία γραμμή ανά αριθμημένη θέση ή καμπίνα. Το μοντέλο κρατά μόνο
     * χωρητικότητες, οπότε το αρχείο χρησιμοποιείται για έλεγχο συνέπειας με το PLOIA.DAT.
     */
    private void checkSeats(List<Row> rows) {
        Map<String, Integer> counted = new HashMap<>();       // π.χ. "KYD/ΘΕΣΗ" → 300
        Set<String> numbers = new HashSet<>();
        forEachRow(rows, row -> {
            String shipCode = known(ships, row, "PLOIO").getShipId();
            String category = row.get("KATIGORIA");
            Integer beds = BEDS.get(category);
            if (beds == null) {
                throw new IllegalArgumentException("άγνωστη κατηγορία θέσης " + category);
            }
            String number = required(row, "ARITHMOS");
            int listedBeds = value(row, "KLINES", TucresFormat::count);
            value(row, "KONTA_ANELKYSTIRA", TucresFormat::yesNo);
            if (listedBeds != beds) {
                warnings.add(row.where() + ": " + category + " με " + listedBeds + " κλίνες αντί για " + beds);
            }
            if (!numbers.add(shipCode + "/" + category + "/" + number)) {
                warnings.add(row.where() + ": ο αριθμός " + number + " υπάρχει ξανά στο " + shipCode);
            }
            counted.merge(shipCode + "/" + category, 1, Integer::sum);
        });
        for (Ship ship : ships.values()) {
            for (String category : List.of("ΘΕΣΗ", "ΚΑΜΠΙΝΑ2", "ΚΑΜΠΙΝΑ4")) {
                int capacity = seatsOf(ship, SEAT_CATEGORIES.get(category));
                int listed = counted.getOrDefault(ship.getShipId() + "/" + category, 0);
                if (capacity != listed) {
                    warnings.add("THESEIS.DAT: το πλοίο " + ship.getShipId() + " έχει " + capacity + " " + category
                            + " στο PLOIA.DAT αλλά " + listed + " αριθμημένες");
                }
            }
        }
    }

    private void readLines(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(lines, required(row, "KOD"));
            Port portA = known(ports, row, "LIMANI_A");
            Port portB = known(ports, row, "LIMANI_B");
            if (portA == portB) {
                throw new IllegalArgumentException("η γραμμή έχει το ίδιο λιμάνι στα δύο άκρα");
            }
            int minutes = value(row, "DIARKEIA_LEPTA", TucresFormat::count);
            if (minutes == 0) {
                throw new IllegalArgumentException("μηδενική διάρκεια ταξιδιού");
            }
            String usualShip = known(ships, row, "SYNITHES_PLOIO").getShipId();
            lines.put(code, new Line(code, portA, portB, Duration.ofMinutes(minutes), usualShip));
        });
    }

    /**
     * Η τιμολόγηση ({@link TariffPricingService}) έχει σταθερές περιόδους: υψηλή 1/6–30/9,
     * χαμηλή την υπόλοιπη χρονιά. Αν το EPOXES.DAT γράφει άλλες, ισχύουν οι σταθερές.
     */
    private void readSeasons(List<Row> rows) {
        forEachRow(rows, row -> {
            Season season = SEASONS.get(row.get("EPOXI"));
            if (season == null) {
                throw new IllegalArgumentException("άγνωστη περίοδος " + row.get("EPOXI"));
            }
            if (!seasons.add(season)) {
                throw new IllegalArgumentException("η περίοδος " + row.get("EPOXI") + " υπάρχει ξανά");
            }
            String period = row.get("APO_HHMM") + "-" + row.get("EOS_HHMM");
            String expected = season == Season.HIGH ? "01/06-30/09" : "01/10-31/05";
            if (!period.equals(expected)) {
                warnings.add(row.where() + ": η περίοδος " + period + " διαφέρει από την " + expected
                        + " της τιμολόγησης, που ισχύει");
            }
        });
        for (Map.Entry<String, Season> season : SEASONS.entrySet()) {
            if (!seasons.contains(season.getValue())) {
                errors.add("EPOXES.DAT: λείπει η περίοδος " + season.getKey());
            }
        }
    }

    private void readPrices(List<Row> rows) {
        Set<String> seen = new HashSet<>();
        forEachRow(rows, row -> {
            String category = row.get("KATIGORIA");
            BigDecimal amount = value(row, "TIMI_EUR", TucresFormat::decimal);
            if (amount.signum() < 0) {
                throw new IllegalArgumentException("αρνητική τιμή " + amount);
            }
            if (category.equals("ΤΕΛΟΣ_ΥΠΗΡΕΣΙΑΣ")) {
                if (amount.compareTo(TariffPricingService.SERVICE_FEE) != 0) {
                    warnings.add(row.where() + ": τέλος υπηρεσίας " + amount + " €, ενώ η εφαρμογή χρεώνει "
                            + TariffPricingService.SERVICE_FEE + " € ανά επιβάτη (επιχειρηματικός κανόνας 9)");
                }
                return;
            }
            Line line = known(lines, row, "GRAMMI");
            Season season = SEASONS.get(row.get("EPOXI"));
            if (season == null || !seasons.contains(season)) {
                throw new IllegalArgumentException("άγνωστη περίοδος " + row.get("EPOXI"));
            }
            Price price;
            if (SEAT_CATEGORIES.containsKey(category)) {
                price = new Price(TariffCategoryType.SEAT, SEAT_CATEGORIES.get(category).name(), season, amount);
            } else if (VEHICLE_CATEGORIES.containsKey(category)) {
                price = new Price(TariffCategoryType.VEHICLE, VEHICLE_CATEGORIES.get(category).name(), season, amount);
            } else {
                throw new IllegalArgumentException("άγνωστη κατηγορία " + category);
            }
            if (!seen.add(line.code() + "/" + category + "/" + season)) {
                throw new IllegalArgumentException("δεύτερη τιμή για " + line.code() + " " + category + " "
                        + row.get("EPOXI"));
            }
            prices.computeIfAbsent(line.code(), code -> new ArrayList<>()).add(price);
        });
    }

    private void readRoutes(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(routes, required(row, "KOD"));
            Line line = known(lines, row, "GRAMMI");
            String direction = row.get("KATEYTHYNSI");
            if (!direction.equals("AB") && !direction.equals("BA")) {
                throw new IllegalArgumentException("η KATEYTHYNSI πρέπει να είναι AB ή BA");
            }
            boolean forward = direction.equals("AB");
            Ship ship = known(ships, row, "PLOIO");
            Port from = forward ? line.portA() : line.portB();
            Port to = forward ? line.portB() : line.portA();
            // Γραμμή με ανενεργό λιμάνι ή πλοίο εκτός υπηρεσίας μπαίνει ανενεργή: δεν βγάζει δρομολόγια.
            boolean active = !unavailablePorts.contains(from.getPortCode())
                    && !unavailablePorts.contains(to.getPortCode())
                    && !unavailableShips.contains(ship.getShipId());
            List<Price> linePrices = prices.getOrDefault(line.code(), List.of());
            if (linePrices.isEmpty()) {
                throw new IllegalArgumentException("η γραμμή " + line.code() + " δεν έχει τιμές στο TIMES.DAT");
            }
            Route route = new Route(code,
                    value(row, "ANAXORISI", TucresFormat::time),
                    line.duration(),
                    value(row, "IMERES_DTTPPSK", TucresFormat::weekdays),
                    value(row, "APO", TucresFormat::date),
                    value(row, "EOS", TucresFormat::date),
                    active,
                    from,
                    to,
                    ship);
            for (Price price : linePrices) {
                // Το ποσοστό έκπτωσης μονίμων κατοίκων δεν υπάρχει στα .DAT: null = το προεπιλεγμένο της τιμολόγησης.
                route.addRouteTariff(new RouteTariff(price.type(), price.category(), price.season(), price.amount(), null));
            }
            routes.put(code, route);
            if (!ship.getShipId().equals(line.usualShip())) {
                warnings.add(row.where() + ": το πρότυπο " + code + " έχει πλοίο " + ship.getShipId()
                        + " ενώ το συνηθισμένο πλοίο της γραμμής είναι " + line.usualShip());
            }
            List<String> unpriced = unpricedCategories(route);
            if (!unpriced.isEmpty()) {
                warnings.add(row.where() + ": το πρότυπο " + code + " δεν έχει τιμή για " + String.join(", ", unpriced)
                        + " του πλοίου " + ship.getShipId() + "· αυτές οι θέσεις δεν θα πωλούνται");
            }
        });
    }

    private void readAgencies(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(agencies, required(row, "KOD"));
            String taxId = row.get("AFM");
            if (!taxId.matches("\\d{9}")) {
                throw new IllegalArgumentException("το AFM πρέπει να έχει 9 ψηφία");
            }
            BigDecimal commission = value(row, "PROMITHEIA_POSOSTO", TucresFormat::decimal);
            if (commission.signum() < 0 || commission.compareTo(new BigDecimal("100")) > 0) {
                throw new IllegalArgumentException("η προμήθεια πρέπει να είναι από 0 έως 100%");
            }
            BigDecimal creditLimit = value(row, "ORIO_PISTOSIS", TucresFormat::decimal);
            if (creditLimit.signum() < 0) {
                throw new IllegalArgumentException("αρνητικό όριο πίστωσης");
            }
            // Το KOD είναι και ο κωδικός του πρακτορείου στην υπηρεσία πρακτορείων. Ξεκινά χωρίς οφειλή.
            AgencyWallet wallet = new AgencyWallet(BigDecimal.ZERO.setScale(2), creditLimit);
            agencies.put(code, new Agency(code, required(row, "EPONYMIA"), taxId, code, commission, true, wallet));
        });
        warnings.add("PRAKTOREIA.DAT: το EMAIL και το TILEFONO δεν αποθηκεύονται (το Agency δεν έχει τέτοια πεδία)");
    }

    private void readCustomers(List<Row> rows) {
        forEachRow(rows, row -> {
            String code = unique(customers, required(row, "KOD"));
            String fullName = required(row, "ONOMA") + " " + required(row, "EPONYMO");
            String email = row.get("EMAIL");
            if (!EMAIL.matcher(email).matches()) {
                throw new IllegalArgumentException("άκυρο EMAIL '" + email + "'");
            }
            String phone = row.get("KINITO");
            if (!phone.isEmpty() && !phone.matches("\\d{10}")) {
                throw new IllegalArgumentException("το KINITO πρέπει να έχει 10 ψηφία");
            }
            value(row, "IMNIA_GENNISIS", TucresFormat::date);
            customers.put(code, new Customer(code, code, fullName, email, phone.isEmpty() ? null : phone, null,
                    ChannelType.EMAIL));
            if (phone.isEmpty()) {
                warnings.add(row.where() + ": ο πελάτης " + code + " δεν έχει κινητό· ειδοποιήσεις μόνο με email");
            }
        });
        warnings.add("PELATES.DAT: η ημερομηνία γέννησης και η μόνιμη κατοικία ελέγχονται αλλά δεν αποθηκεύονται·"
                + " η κατηγορία κάθε επιβάτη δηλώνεται στην κράτηση");
    }

    // ---------------------------------------------------------------- βοηθητικά

    /** Τρέχει την ενέργεια για κάθε γραμμή· ό,τι πάει στραβά σε μία γραμμή γίνεται σφάλμα με τον αριθμό της. */
    private void forEachRow(List<Row> rows, Consumer<Row> action) {
        for (Row row : rows) {
            try {
                action.accept(row);
            } catch (IllegalArgumentException | IllegalStateException e) {
                errors.add(row.where() + ": " + e.getMessage());
            }
        }
    }

    private static String required(Row row, String column) {
        String value = row.get(column);
        if (value.isEmpty()) {
            throw new IllegalArgumentException("κενό πεδίο " + column);
        }
        return value;
    }

    /** Μετατρέπει ένα πεδίο και, αν είναι άκυρο, λέει σε ποια στήλη. */
    private static <T> T value(Row row, String column, Function<String, T> parser) {
        try {
            return parser.apply(row.get(column));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(column + ": " + e.getMessage(), e);
        }
    }

    /** Το αντικείμενο που δείχνει ο κωδικός της στήλης, π.χ. το λιμάνι του LIMANI_A. */
    private static <T> T known(Map<String, T> items, Row row, String column) {
        T item = items.get(row.get(column));
        if (item == null) {
            throw new IllegalArgumentException("άγνωστος κωδικός " + row.get(column) + " στο " + column);
        }
        return item;
    }

    private static String unique(Map<String, ?> items, String code) {
        if (items.containsKey(code)) {
            throw new IllegalArgumentException("ο κωδικός " + code + " υπάρχει ξανά");
        }
        return code;
    }

    private static void addSeats(Ship ship, SeatCategory category, int seats) {
        if (seats > 0) {                                     // 0 = η κατηγορία δεν υπάρχει στο πλοίο
            ship.addSeatCapacity(new ShipSeatCapacity(category, seats));
        }
    }

    private static void addVehicles(Ship ship, VehicleCategory category, int spots) {
        if (spots > 0) {
            ship.addVehicleCapacity(new ShipVehicleCapacity(category, spots));
        }
    }

    private static int seatsOf(Ship ship, SeatCategory category) {
        for (ShipSeatCapacity capacity : ship.getSeatCapacities()) {
            if (capacity.getSeatCategory() == category) {
                return capacity.getTotalSeats();
            }
        }
        return 0;
    }

    /** Κατηγορίες του πλοίου που δεν έχουν τιμή σε κάποια περίοδο, π.χ. {@code CABIN_2_BED/HIGH}. */
    private List<String> unpricedCategories(Route route) {
        List<String> categories = new ArrayList<>();
        for (ShipSeatCapacity capacity : route.getDefaultShip().getSeatCapacities()) {
            categories.add(TariffCategoryType.SEAT + "/" + capacity.getSeatCategory().name());
        }
        for (ShipVehicleCapacity capacity : route.getDefaultShip().getVehicleCapacities()) {
            categories.add(TariffCategoryType.VEHICLE + "/" + capacity.getVehicleCategory().name());
        }
        List<String> missing = new ArrayList<>();
        for (String category : categories) {
            for (Season season : seasons) {
                boolean priced = route.getRouteTariffs().stream().anyMatch(tariff ->
                        (tariff.getCategoryType() + "/" + tariff.getCategoryName()).equals(category)
                                && tariff.getSeason() == season);
                if (!priced) {
                    missing.add(category.substring(category.indexOf('/') + 1) + "/" + season);
                }
            }
        }
        return missing;
    }

    private void clear() {
        errors.clear();
        warnings.clear();
        ports.clear();
        ships.clear();
        unavailablePorts.clear();
        unavailableShips.clear();
        lines.clear();
        seasons.clear();
        prices.clear();
        routes.clear();
        agencies.clear();
        customers.clear();
    }

    private ImportReport report(boolean saved) {
        Map<String, Integer> imported = new LinkedHashMap<>();
        if (saved) {
            imported.put("λιμάνια", ports.size());
            imported.put("πλοία", ships.size());
            imported.put("πρότυπα δρομολογίων", routes.size());
            imported.put("τιμές", routes.values().stream().mapToInt(route -> route.getRouteTariffs().size()).sum());
            imported.put("πρακτορεία", agencies.size());
            imported.put("πελάτες", customers.size());
        }
        return new ImportReport(imported, errors, warnings);
    }

    /**
     * Μετατρέπει τα .DAT στα αρχεία JSON της εφαρμογής και τυπώνει την αναφορά.
     * Ορίσματα (προαιρετικά): φάκελος .DAT (προεπιλογή {@code data/demo/legacy}) και
     * φάκελος JSON (προεπιλογή {@code data/demo/seed}).
     */
    public static void main(String[] args) {
        Path legacy = Path.of(args.length > 0 ? args[0] : "data/demo/legacy");
        Path json = Path.of(args.length > 1 ? args[1] : "data/demo/seed");
        ImportReport report = new LegacyImporter(new JsonDAOFactory(json)).importFolder(legacy);
        System.out.println(report.summary());
        if (!report.succeeded()) {
            System.exit(1);
        }
    }
}
