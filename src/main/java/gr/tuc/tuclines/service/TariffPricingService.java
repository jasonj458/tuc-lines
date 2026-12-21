package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.policy.DiscountPolicy;
import gr.tuc.tuclines.policy.FixedAmountDiscount;
import gr.tuc.tuclines.policy.PercentageDiscount;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Τιμολόγηση κράτησης από τα τιμολόγια της γραμμής (L2).
 *
 * <p>Επιβάτης: ναύλος τιμολογίου (κατηγορία θέσης + εποχή) − έκπτωση + λιμενικό τέλος
 * + τέλος υπηρεσίας 1,50 €. Όχημα: μόνο ο ναύλος του τιμολογίου. Οι εκπτώσεις είναι
 * {@link DiscountPolicy} (Strategy): η υπηρεσία διαλέγει την πολιτική και απλώς καλεί
 * {@code discountFor(fare)}.</p>
 */
public class TariffPricingService implements PricingService {

    /** BR-03: τέλος ανά επιβατικό εισιτήριο (και βρέφους), όχι ανά όχημα. */
    public static final BigDecimal SERVICE_FEE = new BigDecimal("1.50");

    /** BR-22: η τιμή μένει κλειδωμένη όσο και η δέσμευση. */
    public static final int PRICE_LOCK_MINUTES = TripInventoryService.HOLD_MINUTES;

    /** BR-16: έκπτωση κατοίκου όταν το τιμολόγιο δεν ορίζει δική του. */
    private static final BigDecimal DEFAULT_RESIDENT_PCT = new BigDecimal("30");
    private static final DiscountPolicy GROUP_DISCOUNT = new PercentageDiscount(new BigDecimal("20"));

    private static final BigDecimal ZERO = new BigDecimal("0.00");

    private final TripDAO trips;
    private final java.util.function.IntSupplier priceLockMinutes;
    private final Map<String, DiscountRule> promoCodes;     // κωδικός προσφοράς -> κανόνας

    public TariffPricingService(TripDAO trips, Map<String, DiscountRule> promoCodes) {
        this(trips, promoCodes, () -> PRICE_LOCK_MINUTES);
    }

    public TariffPricingService(TripDAO trips, Map<String, DiscountRule> promoCodes,
            java.util.function.IntSupplier priceLockMinutes) {
        this.trips = Objects.requireNonNull(trips, "trips");
        this.priceLockMinutes = Objects.requireNonNull(priceLockMinutes, "priceLockMinutes");
        var normalized = new java.util.LinkedHashMap<String, DiscountRule>();
        Objects.requireNonNull(promoCodes, "promoCodes").forEach((code, rule) -> {
            if (code != null && !code.isBlank() && rule != null) {
                normalized.put(code.strip().toUpperCase(Locale.ROOT), rule);
            }
        });
        this.promoCodes = Map.copyOf(normalized);
    }

    public TariffPricingService(TripDAO trips) {
        this(trips, Map.of());
    }

    @Override
    public PriceQuote quote(PricingRequest request) throws BookingException {
        return quote(request, true);
    }

    PriceQuote quote(PricingRequest request, boolean splitCabins) throws BookingException {
        if (request == null) {
            throw invalid("Λείπει το αίτημα τιμολόγησης.");
        }
        Trip trip = trips.findById(request.tripCode())
                .orElseThrow(() -> invalid("Άγνωστο δρομολόγιο " + request.tripCode() + "."));
        Route route = trip.getRoute();
        List<RouteTariff> tariffs = route.getRouteTariffs();
        if (!route.getRouteCode().equals(request.routeCode())) {
            throw invalid("Το δρομολόγιο " + trip.getTripCode() + " δεν ανήκει στη γραμμή " + request.routeCode() + ".");
        }
        // Η εποχή κρίνεται από την προγραμματισμένη αναχώρηση του δρομολογίου, όχι από το αίτημα.
        LocalDate departureDate = trip.getOriginalDepartureDateTime().toLocalDate();
        Season season = seasonOf(departureDate);
        BigDecimal portFee = money(route.getDeparturePort().getPortFee());
        DiscountRule promo = findPromo(request.promoCode());

        // 1. Ναύλος και έκπτωση κάθε επιβάτη (οι καμπίνες πελατών μοιράζονται ανά καμπίνα).
        List<BigDecimal> fares = splitCabins
                ? splitCabinFares(request.passengers(), route, tariffs, season, departureDate)
                : baseFares(request.passengers(), route, tariffs, season, departureDate);
        List<BigDecimal> discounts = new ArrayList<>();
        boolean group = request.passengers().size() >= 10;
        for (int i = 0; i < request.passengers().size(); i++) {
            PassengerRequest passenger = request.passengers().get(i);
            RouteTariff tariff = tariff(route, tariffs, TariffCategoryType.SEAT, passenger.seatCategory().name(), season);
            discounts.add(passengerDiscount(passenger, tariff, promo, fares.get(i), group));
        }

        // 2. BR-19: σταθερό κουπόνι μία φορά ανά κράτηση, μοιρασμένο αναλογικά.
        if (promo != null && promo.getDiscountType() == DiscountType.PROMO_FIXED_AMOUNT) {
            shareFixedPromo(promo.getFixedAmount(), fares, discounts);
        }

        // 3. Γραμμές επιβατών και σύνολα.
        List<PriceQuote.PassengerPrice> passengerLines = new ArrayList<>();
        BigDecimal fareTotal = ZERO;
        BigDecimal discountTotal = ZERO;
        BigDecimal portFeeTotal = ZERO;
        BigDecimal serviceFeeTotal = ZERO;
        for (int i = 0; i < request.passengers().size(); i++) {
            PassengerRequest passenger = request.passengers().get(i);
            BigDecimal fare = fares.get(i);
            BigDecimal discount = discounts.get(i);
            BigDecimal finalPrice = fare.subtract(discount).add(portFee).add(SERVICE_FEE);
            passengerLines.add(new PriceQuote.PassengerPrice(passenger.fullName(), passenger.seatCategory(),
                    fare, discount, portFee, SERVICE_FEE, finalPrice));
            fareTotal = fareTotal.add(fare);
            discountTotal = discountTotal.add(discount);
            portFeeTotal = portFeeTotal.add(portFee);
            serviceFeeTotal = serviceFeeTotal.add(SERVICE_FEE);
        }

        // 4. Οχήματα: μόνο ναύλος, χωρίς εκπτώσεις και τέλη.
        List<PriceQuote.VehiclePrice> vehicleLines = new ArrayList<>();
        for (VehicleRequest vehicle : request.vehicles()) {
            BigDecimal fare = money(tariff(route, tariffs, TariffCategoryType.VEHICLE, vehicle.category().name(), season)
                    .getBasePrice());
            vehicleLines.add(new PriceQuote.VehiclePrice(vehicle.category(), vehicle.licensePlate(), fare));
            fareTotal = fareTotal.add(fare);
        }

        BigDecimal total = fareTotal.subtract(discountTotal).add(portFeeTotal).add(serviceFeeTotal);
        return new PriceQuote(total, fareTotal, discountTotal, portFeeTotal, serviceFeeTotal,
                passengerLines, vehicleLines, SystemClock.getInstance().now().plusMinutes(priceLockMinutes.getAsInt()));
    }

    static int cabinBerths(SeatCategory category) {
        return switch (category) {
            case CABIN_2_BED -> 2;
            case CABIN_4_BED -> 4;
            default -> 1;
        };
    }

    private static List<BigDecimal> baseFares(List<PassengerRequest> passengers, Route route,
            List<RouteTariff> tariffs, Season season, LocalDate departureDate) throws BookingException {
        List<BigDecimal> baseFares = new ArrayList<>(passengers.size());
        for (PassengerRequest passenger : passengers) {
            requireAgeFitsCategory(passenger, departureDate);
            RouteTariff tariff = tariff(route, tariffs, TariffCategoryType.SEAT, passenger.seatCategory().name(), season);
            baseFares.add(money(tariff.getBasePrice()));
        }
        return baseFares;
    }

    private static List<BigDecimal> splitCabinFares(List<PassengerRequest> passengers, Route route,
            List<RouteTariff> tariffs, Season season, LocalDate departureDate) throws BookingException {
        List<BigDecimal> baseFares = new ArrayList<>(passengers.size());
        Map<SeatCategory, List<Integer>> cabinOccupants = new java.util.EnumMap<>(SeatCategory.class);
        for (int i = 0; i < passengers.size(); i++) {
            PassengerRequest passenger = passengers.get(i);
            requireAgeFitsCategory(passenger, departureDate);
            RouteTariff tariff = tariff(route, tariffs, TariffCategoryType.SEAT, passenger.seatCategory().name(), season);
            baseFares.add(money(tariff.getBasePrice()));
            if (passenger.category() != PassengerCategory.INFANT && cabinBerths(passenger.seatCategory()) > 1) {
                cabinOccupants.computeIfAbsent(passenger.seatCategory(), ignored -> new ArrayList<>()).add(i);
            }
        }
        for (Map.Entry<SeatCategory, List<Integer>> entry : cabinOccupants.entrySet()) {
            int berths = cabinBerths(entry.getKey());
            List<Integer> indices = entry.getValue();
            for (int start = 0; start < indices.size(); start += berths) {
                int end = Math.min(start + berths, indices.size());
                int count = end - start;
                if (count <= 1) {
                    continue;
                }
                BigDecimal cabinFare = baseFares.get(indices.get(start));
                BigDecimal share = cabinFare.divide(BigDecimal.valueOf(count), 2, RoundingMode.DOWN);
                BigDecimal remainder = cabinFare.subtract(share.multiply(BigDecimal.valueOf(count)));
                for (int j = start; j < end; j++) {
                    BigDecimal owed = j == end - 1 ? share.add(remainder) : share;
                    baseFares.set(indices.get(j), owed);
                }
            }
        }
        return baseFares;
    }

    /** BR-01: υψηλή περίοδος 1/6–30/9, με βάση την ημερομηνία αναχώρησης. */
    public static Season seasonOf(LocalDate departureDate) {
        int month = departureDate.getMonthValue();
        return month >= 6 && month <= 9 ? Season.HIGH : Season.LOW;
    }

    /**
     * BR-18: ισχύει μόνο η μεγαλύτερη έκπτωση (κατηγορίας ή ποσοστιαίας προσφοράς).
     * Εξαίρεση ο κάτοικος: πρώτα η έκπτωση κατοίκου και μετά η προσφορά στο υπόλοιπο.
     */
    private BigDecimal passengerDiscount(PassengerRequest passenger, RouteTariff tariff, DiscountRule promo,
            BigDecimal fare, boolean group) {
        BigDecimal categoryOff = categoryPolicy(passenger, tariff).discountFor(fare);
        if (group) {
            // Οι υποστηριζόμενες κατηγορίες δεν περιλαμβάνουν καμπίνα Lux.
            categoryOff = categoryOff.max(GROUP_DISCOUNT.discountFor(fare));
        }
        if (promo == null || promo.getDiscountType() != DiscountType.PROMO_PERCENTAGE) {
            return categoryOff;
        }
        DiscountPolicy promoPolicy = DiscountPolicy.of(promo);
        if (passenger.category() == PassengerCategory.ISLAND_RESIDENT && hasDiscountDocument(passenger)) {
            BigDecimal residentOff = categoryPolicy(passenger, tariff).discountFor(fare);
            return categoryOff.max(residentOff.add(promoPolicy.discountFor(fare.subtract(residentOff))));
        }
        return categoryOff.max(promoPolicy.discountFor(fare));
    }

    /**
     * BR-14: βρέφος έως 4 ετών, παιδί 5–11, με βάση την ηλικία την ημέρα αναχώρησης.
     * Τα δικαιολογητικά των υπόλοιπων κατηγοριών ελέγχονται στο λιμάνι.
     */
    private static void requireAgeFitsCategory(PassengerRequest passenger, LocalDate departureDate)
            throws BookingException {
        if (passenger.dateOfBirth().isAfter(departureDate)) {
            throw invalid("Η ημερομηνία γέννησης του " + passenger.fullName() + " είναι μετά την αναχώρηση.");
        }
        int age = Period.between(passenger.dateOfBirth(), departureDate).getYears();
        boolean wrongInfant = passenger.category() == PassengerCategory.INFANT && age > 4;
        boolean wrongChild = passenger.category() == PassengerCategory.CHILD && (age < 5 || age > 11);
        if (wrongInfant || wrongChild) {
            String label = passenger.category() == PassengerCategory.INFANT ? "Βρέφος (0-4)" : "Παιδί (5-11)";
            throw new BookingException("Η ηλικία του " + passenger.fullName() + " δεν ταιριάζει στην κατηγορία "
                    + label + ".", BookingException.Reason.INVALID_DISCOUNT);
        }
    }

    /** Η πολιτική έκπτωσης (Strategy) για την κατηγορία του επιβάτη (BR-13 έως BR-16). */
    private DiscountPolicy categoryPolicy(PassengerRequest passenger, RouteTariff tariff) {
        switch (passenger.category()) {
            case INFANT:
                return new PercentageDiscount(new BigDecimal("100"));      // BR-14: μηδενικός ναύλος
            case CHILD:
                return new PercentageDiscount(new BigDecimal("50"));
            case LARGE_FAMILY:
            case DISABLED:
            case DISABLED_COMPANION:
                return new PercentageDiscount(new BigDecimal(hasDiscountDocument(passenger) ? "50" : "0"));
            case STUDENT:
                boolean simpleSeat = passenger.seatCategory() == SeatCategory.DECK
                        || passenger.seatCategory() == SeatCategory.NUMBERED_SEAT;
                return new PercentageDiscount(new BigDecimal(simpleSeat && hasDiscountDocument(passenger) ? "25" : "0"));
            case ISLAND_RESIDENT:
                if (!hasDiscountDocument(passenger)) {
                    return new PercentageDiscount(BigDecimal.ZERO);
                }
                // Το residentDiscountPct είναι ποσοστιαίες μονάδες, όπως στο PercentageDiscount: 30 = 30%.
                BigDecimal pct = tariff.getResidentDiscountPct();
                return new PercentageDiscount(pct != null ? pct : DEFAULT_RESIDENT_PCT);  // BR-16
            default:
                return new PercentageDiscount(BigDecimal.ZERO);             // ADULT: καμία έκπτωση
        }
    }

    private static boolean hasDiscountDocument(PassengerRequest passenger) {
        return passenger.discountDocumentNumber() != null && !passenger.discountDocumentNumber().isBlank();
    }

    /**
     * Μοιράζει το κουπόνι στους επιβάτες ανάλογα με τον υπόλοιπο ναύλο του καθενός.
     * Τα περισσεύματα στρογγυλοποίησης μοιράζονται ανά λεπτό μόνο σε επιβάτες με θετικό
     * υπόλοιπο, ανεξάρτητα από τη σειρά τους στη λίστα. Κανένας ναύλος δεν γίνεται αρνητικός.
     */
    private static void shareFixedPromo(BigDecimal amount, List<BigDecimal> fares, List<BigDecimal> discounts) {
        int count = fares.size();
        BigDecimal[] net = new BigDecimal[count];
        BigDecimal netTotal = ZERO;
        for (int i = 0; i < count; i++) {
            net[i] = fares.get(i).subtract(discounts.get(i));
            netTotal = netTotal.add(net[i]);
        }
        if (netTotal.signum() <= 0) {
            return;
        }
        BigDecimal coupon = money(amount).min(netTotal);     // το κουπόνι δεν ξεπερνά το σύνολο
        if (coupon.signum() <= 0) {
            return;
        }

        BigDecimal[] remainingNet = new BigDecimal[count];
        BigDecimal left = coupon;
        for (int i = 0; i < count; i++) {
            BigDecimal exact = coupon.multiply(net[i]);
            BigDecimal base = exact.divide(netTotal, 2, RoundingMode.DOWN);
            BigDecimal applied = new FixedAmountDiscount(base).discountFor(net[i]);
            discounts.set(i, discounts.get(i).add(applied));
            remainingNet[i] = net[i].subtract(applied);
            left = left.subtract(applied);
        }

        if (left.signum() <= 0) {
            return;
        }

        List<Integer> eligible = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--) {
            if (remainingNet[i].signum() > 0) {
                eligible.add(i);
            }
        }

        while (left.signum() > 0) {
            boolean progressed = false;
            for (int idx : eligible) {
                if (left.signum() <= 0) {
                    break;
                }
                if (remainingNet[idx].signum() <= 0) {
                    continue;
                }
                BigDecimal step = left.min(remainingNet[idx]);
                BigDecimal applied = new FixedAmountDiscount(step).discountFor(remainingNet[idx]);
                if (applied.signum() > 0) {
                    discounts.set(idx, discounts.get(idx).add(applied));
                    remainingNet[idx] = remainingNet[idx].subtract(applied);
                    left = left.subtract(applied);
                    progressed = true;
                }
            }
            if (!progressed) {
                break;
            }
        }
    }

    private static RouteTariff tariff(Route route, List<RouteTariff> tariffs, TariffCategoryType type,
            String categoryName, Season season)
            throws BookingException {
        for (RouteTariff tariff : tariffs) {
            if (tariff.getCategoryType() == type && tariff.getCategoryName().equals(categoryName)
                    && tariff.getSeason() == season) {
                if (tariff.getBasePrice().signum() < 0) {
                    throw invalid("Αρνητική τιμή στο τιμολόγιο " + categoryName + ".");
                }
                return tariff;
            }
        }
        throw invalid("Η γραμμή " + route.getRouteCode() + " δεν έχει τιμή για " + categoryName + ".");
    }

    DiscountRule findPromo(String code) throws BookingException {
        if (code == null || code.isBlank()) {
            return null;
        }
        DiscountRule rule = promoCodes.get(code.strip().toUpperCase(Locale.ROOT));
        if (rule == null || (rule.getDiscountType() != DiscountType.PROMO_PERCENTAGE
                && rule.getDiscountType() != DiscountType.PROMO_FIXED_AMOUNT)) {
            throw new BookingException("Μη έγκυρος κωδικός προσφοράς.", BookingException.Reason.INVALID_DISCOUNT);
        }
        return rule;
    }

    private static BigDecimal money(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, BookingException.Reason.INVALID_REQUEST);
    }
}
