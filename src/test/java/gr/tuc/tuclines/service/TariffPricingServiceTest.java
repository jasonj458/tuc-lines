package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.DiscountRule;
import gr.tuc.tuclines.model.booking.DiscountType;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.simulation.SystemClock;

class TariffPricingServiceTest {

    private TariffPricingService pricing;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(ServiceFixtures.NOW);
        Map<String, DiscountRule> promos = Map.of(
                "SUMMER10", new DiscountRule("SUMMER10", DiscountType.PROMO_PERCENTAGE, new BigDecimal("10"), null),
                "MINUS20", new DiscountRule("MINUS20", DiscountType.PROMO_FIXED_AMOUNT, null, new BigDecimal("20")),
                "CENT", new DiscountRule("CENT", DiscountType.PROMO_FIXED_AMOUNT, null, new BigDecimal("0.01")));
        pricing = new TariffPricingService(ServiceFixtures.daos().getTripDAO(), promos);
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    private PriceQuote quote(String promo, List<VehicleRequest> vehicles, PassengerRequest... passengers)
            throws BookingException {
        return pricing.quote(new PricingRequest("T1", "R1", ServiceFixtures.DEPARTURE.toLocalDate(),
                List.of(passengers), vehicles, promo));
    }

    private PriceQuote quote(PassengerRequest... passengers) throws BookingException {
        return quote(null, List.of(), passengers);
    }

    private static BigDecimal euros(String amount) {
        return new BigDecimal(amount);
    }

    @Test
    void adultPaysFarePlusPortFeePlusServiceFee() throws BookingException {
        PriceQuote q = quote(ServiceFixtures.adult("Μαρία", SeatCategory.DECK));
        // 40 ναύλος + 2 λιμενικό + 1,50 τέλος υπηρεσίας
        assertEquals(euros("43.50"), q.totalAmount());
        assertEquals(ServiceFixtures.NOW.plusMinutes(5), q.validUntil());
    }

    @Test
    void highSeasonIsJuneToSeptember() {
        assertEquals(Season.HIGH, TariffPricingService.seasonOf(LocalDate.of(2027, 6, 1)));
        assertEquals(Season.HIGH, TariffPricingService.seasonOf(LocalDate.of(2027, 9, 30)));
        assertEquals(Season.LOW, TariffPricingService.seasonOf(LocalDate.of(2027, 10, 1)));
    }

    @Test
    void categoryDiscounts() throws BookingException {
        PriceQuote q = quote(
                ServiceFixtures.passenger("Παιδί", PassengerCategory.CHILD, SeatCategory.DECK),
                ServiceFixtures.passenger("Φοιτητής", PassengerCategory.STUDENT, SeatCategory.DECK),
                ServiceFixtures.passenger("Φοιτήτρια", PassengerCategory.STUDENT, SeatCategory.CABIN_2_BED),
                ServiceFixtures.passenger("Κάτοικος", PassengerCategory.ISLAND_RESIDENT, SeatCategory.DECK));
        assertEquals(euros("20.00"), q.passengers().get(0).discount());    // παιδί 50%
        assertEquals(euros("10.00"), q.passengers().get(1).discount());    // φοιτητής 25% στο κατάστρωμα
        assertEquals(euros("0.00"), q.passengers().get(2).discount());     // όχι σε καμπίνα (BR-13)
        assertEquals(euros("12.00"), q.passengers().get(3).discount());    // κάτοικος 30%
    }

    @Test
    void tenthPassengerTriggersTheGroupDiscountForEligibleFares() throws BookingException {
        var adult = ServiceFixtures.adult("Επιβάτης", SeatCategory.DECK);
        assertEquals(euros("0.00"), quote(Collections.nCopies(9, adult).toArray(PassengerRequest[]::new))
                .discountTotal());
        assertEquals(euros("80.00"), quote(Collections.nCopies(10, adult).toArray(PassengerRequest[]::new))
                .discountTotal());
    }

    @Test
    void studentWithoutDeclaredDocumentDoesNotReceiveTheStudentDiscount() throws BookingException {
        var student = new PassengerRequest("Επιβάτης", LocalDate.of(2000, 1, 1),
                PassengerCategory.STUDENT, SeatCategory.DECK, " ", null);
        assertEquals(euros("0.00"), quote(student).discountTotal());
    }

    @Test
    void infantHasZeroFareButPaysFees() throws BookingException {
        PriceQuote q = quote(ServiceFixtures.passenger("Βρέφος", PassengerCategory.INFANT, SeatCategory.DECK));
        assertEquals(euros("3.50"), q.totalAmount());                      // μόνο 2 + 1,50
    }

    @Test
    void onlyTheBiggestDiscountExceptForResidents() throws BookingException {
        PriceQuote q = quote("SUMMER10", List.of(),
                ServiceFixtures.passenger("Παιδί", PassengerCategory.CHILD, SeatCategory.DECK),
                ServiceFixtures.adult("Ενήλικας", SeatCategory.DECK),
                ServiceFixtures.passenger("Κάτοικος", PassengerCategory.ISLAND_RESIDENT, SeatCategory.DECK));
        assertEquals(euros("20.00"), q.passengers().get(0).discount());    // 50% > 10%
        assertEquals(euros("4.00"), q.passengers().get(1).discount());     // μόνο η προσφορά
        assertEquals(euros("14.80"), q.passengers().get(2).discount());    // 12 + 10% του 28
    }

    @Test
    void fixedCouponIsSharedOnceAcrossPassengers() throws BookingException {
        PriceQuote q = quote("MINUS20", List.of(),
                ServiceFixtures.adult("Α", SeatCategory.DECK),               // 40
                ServiceFixtures.adult("Β", SeatCategory.CABIN_2_BED));       // 120
        assertEquals(euros("5.00"), q.passengers().get(0).discount());     // 20 * 40/160
        assertEquals(euros("15.00"), q.passengers().get(1).discount());    // 20 * 120/160
        assertEquals(euros("20.00"), q.discountTotal());
    }

    @Test
    void vehiclePaysOnlyItsFare() throws BookingException {
        PriceQuote q = quote(null, List.of(new VehicleRequest(VehicleCategory.CAR, "ΧΝΑ1234", 0)),
                ServiceFixtures.adult("Οδηγός", SeatCategory.DECK));
        assertEquals(euros("60.00"), q.vehicles().get(0).fare());
        assertEquals(euros("103.50"), q.totalAmount());
    }

    @Test
    void unknownPromoAndMissingTariffAreRejected() {
        BookingException promo = assertThrows(BookingException.class,
                () -> quote("NOPE", List.of(), ServiceFixtures.adult("Α", SeatCategory.DECK)));
        assertEquals(BookingException.Reason.INVALID_DISCOUNT, promo.reason());
        BookingException tariff = assertThrows(BookingException.class,
                () -> quote(ServiceFixtures.adult("Α", SeatCategory.CABIN_4_BED)));
        assertEquals(BookingException.Reason.INVALID_REQUEST, tariff.reason());
    }

    @Test
    void categoryChangePriceUsesTheSameRules() throws BookingException {
        BigDecimal price = pricing.quoteCategoryPrice(new PricingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(),
                List.of(ServiceFixtures.adult("Α", SeatCategory.NUMBERED_SEAT)), List.of(), null));
        assertEquals(euros("53.50"), price);
    }

    @Test
    void requestMustMatchTheRouteOfTheTrip() {
        BookingException e = assertThrows(BookingException.class, () -> pricing.quote(new PricingRequest("T1",
                "R9", ServiceFixtures.DEPARTURE.toLocalDate(),
                List.of(ServiceFixtures.adult("Α", SeatCategory.DECK)), List.of(), null)));
        assertEquals(BookingException.Reason.INVALID_REQUEST, e.reason());
    }

    @Test
    void ageMustFitInfantAndChild() {
        PassengerRequest adultAsInfant = new PassengerRequest("Α", LocalDate.of(1990, 1, 1),
                PassengerCategory.INFANT, SeatCategory.DECK, null, null);
        BookingException e = assertThrows(BookingException.class, () -> quote(adultAsInfant));
        assertEquals(BookingException.Reason.INVALID_DISCOUNT, e.reason());
    }

    @Test
    void fixedCouponAppliesFullAmountRegardlessOfPassengerOrder() throws BookingException {
        PassengerRequest adult = ServiceFixtures.adult("Ενήλικας", SeatCategory.DECK);
        PassengerRequest infant = ServiceFixtures.passenger("Βρέφος", PassengerCategory.INFANT, SeatCategory.DECK);

        PriceQuote infantLast = quote("CENT", List.of(), adult, adult, infant);
        PriceQuote adultLast = quote("CENT", List.of(), adult, infant, adult);

        assertEquals(euros("40.01"), infantLast.discountTotal());
        assertEquals(euros("40.01"), adultLast.discountTotal());
        assertEquals(infantLast.totalAmount(), adultLast.totalAmount());
    }

    @Test
    void fixedCouponWithSmallRemainingFaresAppliesFullAmountWithoutNegativeFare() throws BookingException {
        PassengerRequest adult = ServiceFixtures.adult("Ενήλικας", SeatCategory.DECK);
        PassengerRequest child = ServiceFixtures.passenger("Παιδί", PassengerCategory.CHILD, SeatCategory.DECK);

        PriceQuote q = quote("MINUS20", List.of(), adult, child, adult);
        // 40 + 20 (παιδί μετά 50%) + 40 = 100 καθαρό· 20 ευρώ κουπόνι => 20 έκπτωση παιδιού + 20 κουπόνι = 40.00
        assertEquals(euros("40.00"), q.discountTotal());
        for (PriceQuote.PassengerPrice line : q.passengers()) {
            assertEquals(1, line.fare().compareTo(line.discount()) >= 0 ? 1 : 0);
        }
    }

    @Test
    void birthDateAfterDepartureIsRejectedAndDepartureDayIsAllowed() throws BookingException {
        LocalDate departure = ServiceFixtures.DEPARTURE.toLocalDate();
        for (PassengerCategory category : List.of(
                PassengerCategory.INFANT, PassengerCategory.CHILD, PassengerCategory.ADULT)) {
            PassengerRequest future = new PassengerRequest("Μέλλον", departure.plusDays(1),
                    category, SeatCategory.DECK, null, null);
            BookingException e = assertThrows(BookingException.class, () -> quote(future));
            assertEquals(BookingException.Reason.INVALID_REQUEST, e.reason());
        }

        PassengerRequest newborn = new PassengerRequest("Νεογέννητο", departure,
                PassengerCategory.INFANT, SeatCategory.DECK, null, null);
        assertEquals(euros("3.50"), quote(newborn).totalAmount());
    }

    @Test
    void disabledCompanionGetsFiftyPercentWithDocumentAndPromoLookupIsCaseInsensitive() throws BookingException {
        PassengerRequest companionWithDoc = new PassengerRequest("Συνοδός",
                ServiceFixtures.DEPARTURE.toLocalDate().minusYears(30),
                PassengerCategory.DISABLED_COMPANION, SeatCategory.DECK, "DOC-1", null);
        PassengerRequest companionWithoutDoc = new PassengerRequest("Συνοδός 2",
                ServiceFixtures.DEPARTURE.toLocalDate().minusYears(30),
                PassengerCategory.DISABLED_COMPANION, SeatCategory.DECK, null, null);

        assertEquals(euros("20.00"), quote(companionWithDoc).discountTotal());
        assertEquals(euros("0.00"), quote(companionWithoutDoc).discountTotal());

        var promos = Map.of("DEMO10", new DiscountRule("DEMO10", DiscountType.PROMO_PERCENTAGE,
                BigDecimal.TEN, null));
        var pricingWithPromo = new TariffPricingService(ServiceFixtures.daos().getTripDAO(), promos);
        var q = pricingWithPromo.quote(new PricingRequest("T1", "R1",
                ServiceFixtures.DEPARTURE.toLocalDate(),
                List.of(ServiceFixtures.adult("Ενήλικας", SeatCategory.DECK)), List.of(), " demo10 "));
        assertEquals(euros("4.00"), q.discountTotal());
    }
}
