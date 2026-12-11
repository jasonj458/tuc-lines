package gr.tuc.tuclines.service.stub;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.interfaces.PriceQuote;
import gr.tuc.tuclines.interfaces.PricingRequest;
import gr.tuc.tuclines.interfaces.PricingService;
import gr.tuc.tuclines.interfaces.VehicleRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * {@link PricingService} με σταθερό τιμοκατάλογο, χωρίς εκπτώσεις ή εποχικότητα.
 *
 * <p>Οι τιμές υπάρχουν μόνο για να δουλέψει το GUI· οι κανόνες BR-012–BR-016
 * ανήκουν στην πραγματική υλοποίηση (L2).</p>
 */
public final class StubPricingService implements PricingService {

    private static final Map<SeatCategory, BigDecimal> SEAT_FARES = Map.of(
            SeatCategory.DECK, new BigDecimal("40.00"),
            SeatCategory.NUMBERED_SEAT, new BigDecimal("50.00"),
            SeatCategory.CABIN_2_BED, new BigDecimal("120.00"),
            SeatCategory.CABIN_4_BED, new BigDecimal("180.00"));

    private static final Map<VehicleCategory, BigDecimal> VEHICLE_FARES = Map.of(
            VehicleCategory.CAR, new BigDecimal("60.00"),
            VehicleCategory.MOTORCYCLE, new BigDecimal("20.00"),
            VehicleCategory.TRUCK, new BigDecimal("90.00"));

    private static final BigDecimal PORT_FEE = new BigDecimal("5.00");
    private static final BigDecimal SERVICE_FEE = new BigDecimal("1.50");
    private static final BigDecimal NO_DISCOUNT = new BigDecimal("0.00");
    private static final int PRICE_LOCK_MINUTES = 5;

    private final Clock clock;

    /** Δημιουργεί το stub με το ρολόι του συστήματος. */
    public StubPricingService() {
        this(Clock.systemDefaultZone());
    }

    /**
     * Δημιουργεί το stub με δεδομένο ρολόι, για ντετερμινιστικά tests.
     *
     * @param clock το ρολόι που δίνει την ώρα λήξης του κλειδώματος τιμής
     */
    public StubPricingService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    static void validatePassengers(PricingRequest input) throws BookingException {
        var drivers = new HashSet<Integer>();
        var plates = new HashSet<String>();
        for (PassengerRequest p : input.passengers()) {
            if (p.dateOfBirth().isAfter(input.departureDate())) {
                throw invalid("Γέννηση μετά την αναχώρηση.");
            }
        }
        for (VehicleRequest v : input.vehicles()) {
            int index = v.driverPassengerIndex();
            if (index >= input.passengers().size() || !drivers.add(index)
                    || !plates.add(v.licensePlate().strip().toUpperCase(Locale.ROOT))) {
                throw invalid("Λάθος οδηγός ή διπλή πινακίδα.");
            }
            PassengerRequest driver = input.passengers().get(index);
            if (driver.dateOfBirth().isAfter(input.departureDate().minusYears(18))
                    || driver.category() == PassengerCategory.CHILD
                    || driver.category() == PassengerCategory.INFANT) {
                throw invalid("Ο οδηγός πρέπει να είναι ενήλικος.");
            }
        }
    }

    private static BookingException invalid(String message) {
        return new BookingException(message, BookingException.Reason.INVALID_REQUEST);
    }

    static BigDecimal difference(SeatCategory from, SeatCategory to) {
        return SEAT_FARES.get(to).subtract(SEAT_FARES.get(from));
    }

    @Override
    public PriceQuote quote(PricingRequest request) throws BookingException {
        if (request == null) {
            throw new BookingException("Το αίτημα τιμολόγησης είναι υποχρεωτικό.",
                    BookingException.Reason.INVALID_REQUEST);
        }

        validatePassengers(request);
        List<PriceQuote.PassengerPrice> passengerPrices = new ArrayList<>();
        BigDecimal fareTotal = BigDecimal.ZERO;
        BigDecimal portFeeTotal = BigDecimal.ZERO;
        BigDecimal serviceFeeTotal = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;

        for (PassengerRequest passenger : request.passengers()) {
            BigDecimal fare = SEAT_FARES.get(passenger.seatCategory());
            BigDecimal finalPrice = fare.add(PORT_FEE).add(SERVICE_FEE);
            passengerPrices.add(new PriceQuote.PassengerPrice(
                    passenger.fullName(), passenger.seatCategory(), fare, NO_DISCOUNT,
                    PORT_FEE, SERVICE_FEE, finalPrice));
            fareTotal = fareTotal.add(fare);
            portFeeTotal = portFeeTotal.add(PORT_FEE);
            serviceFeeTotal = serviceFeeTotal.add(SERVICE_FEE);
            total = total.add(finalPrice);
        }

        List<PriceQuote.VehiclePrice> vehiclePrices = new ArrayList<>();
        for (VehicleRequest vehicle : request.vehicles()) {
            BigDecimal fare = VEHICLE_FARES.get(vehicle.category());
            vehiclePrices.add(new PriceQuote.VehiclePrice(
                    vehicle.category(), vehicle.licensePlate(), fare));
            fareTotal = fareTotal.add(fare);
            total = total.add(fare);
        }

        LocalDateTime validUntil = LocalDateTime.now(clock).plusMinutes(PRICE_LOCK_MINUTES);
        return new PriceQuote(total, fareTotal, NO_DISCOUNT, portFeeTotal, serviceFeeTotal,
                passengerPrices, vehiclePrices, validUntil);
    }
}
