package gr.tuc.tuclines.interfaces;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;

/**
 * Ανάλυση τιμής μιας κράτησης: σύνολο, ανά επιβάτη και ανά όχημα.
 *
 * @param totalAmount     το τελικό σύνολο
 * @param fareTotal       το άθροισμα των καθαρών ναύλων
 * @param discountTotal   το άθροισμα των εκπτώσεων
 * @param portFeeTotal    το άθροισμα των λιμενικών φόρων
 * @param serviceFeeTotal το άθροισμα του τέλους παροχής υπηρεσιών
 * @param passengers      η ανάλυση ανά επιβάτη
 * @param vehicles        η ανάλυση ανά όχημα
 * @param validUntil      η ώρα έως την οποία η τιμή μένει κλειδωμένη
 */
public record PriceQuote(
        BigDecimal totalAmount,
        BigDecimal fareTotal,
        BigDecimal discountTotal,
        BigDecimal portFeeTotal,
        BigDecimal serviceFeeTotal,
        List<PassengerPrice> passengers,
        List<VehiclePrice> vehicles,
        LocalDateTime validUntil) {

    public PriceQuote {
        Objects.requireNonNull(totalAmount, "totalAmount");
        Objects.requireNonNull(fareTotal, "fareTotal");
        Objects.requireNonNull(discountTotal, "discountTotal");
        Objects.requireNonNull(portFeeTotal, "portFeeTotal");
        Objects.requireNonNull(serviceFeeTotal, "serviceFeeTotal");
        passengers = List.copyOf(Objects.requireNonNull(passengers, "passengers"));
        vehicles = List.copyOf(Objects.requireNonNull(vehicles, "vehicles"));
        Objects.requireNonNull(validUntil, "validUntil");
    }

    /**
     * Η τιμή ενός επιβάτη.
     *
     * @param fullName   το ονοματεπώνυμο
     * @param seatCategory η κατηγορία θέσης
     * @param fare       ο καθαρός ναύλος
     * @param discount   η έκπτωση
     * @param portFee    ο λιμενικός φόρος
     * @param serviceFee το τέλος παροχής υπηρεσιών
     * @param finalPrice η τελική τιμή του επιβάτη
     */
    public record PassengerPrice(
            String fullName,
            SeatCategory seatCategory,
            BigDecimal fare,
            BigDecimal discount,
            BigDecimal portFee,
            BigDecimal serviceFee,
            BigDecimal finalPrice) {

        public PassengerPrice {
            Objects.requireNonNull(fullName, "fullName");
            Objects.requireNonNull(seatCategory, "seatCategory");
            Objects.requireNonNull(fare, "fare");
            Objects.requireNonNull(discount, "discount");
            Objects.requireNonNull(portFee, "portFee");
            Objects.requireNonNull(serviceFee, "serviceFee");
            Objects.requireNonNull(finalPrice, "finalPrice");
        }
    }

    /**
     * Η τιμή ενός οχήματος.
     *
     * @param category     η κατηγορία οχήματος
     * @param licensePlate η πινακίδα κυκλοφορίας
     * @param fare         ο ναύλος του οχήματος
     */
    public record VehiclePrice(VehicleCategory category, String licensePlate, BigDecimal fare) {

        public VehiclePrice {
            Objects.requireNonNull(category, "category");
            Objects.requireNonNull(licensePlate, "licensePlate");
            Objects.requireNonNull(fare, "fare");
        }
    }
}
