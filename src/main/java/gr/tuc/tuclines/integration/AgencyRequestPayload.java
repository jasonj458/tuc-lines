package gr.tuc.tuclines.integration;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.users.AgencyRequestDetails;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Accommodation;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Passenger;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.Vehicle;
import gr.tuc.tuclines.model.users.AgencyRequestDetails.VehicleCount;
import gr.tuc.tuclines.model.users.AgencyRequestType;

/**
 * Διαβάζει το περιεχόμενο ενός αιτήματος του Agency Service (§3.2) σε {@link AgencyRequestDetails}.
 *
 * <p>Ελλιπές ή άκυρο περιεχόμενο δεν πετά εξαίρεση: επιστρέφεται {@link AgencyRequestDetails#invalid}
 * με τον λόγο, ώστε το αίτημα να πάρει REJECTED με αιτιολογία («ποτέ crash»).</p>
 */
final class AgencyRequestPayload {

    private AgencyRequestPayload() {
    }

    static AgencyRequestDetails read(AgencyRequestType type, Map<?, ?> item) {
        String agencyRef = MockReplies.text(item, "agencyRef");
        try {
            switch (type) {
                case BOOK:
                    return reserve(agencyRef, item);
                case ISSUE:
                    return issue(agencyRef, item);
                case CANCEL:
                    return new AgencyRequestDetails(required(agencyRef, "agencyRef"), null, null, null, 0, null, null,
                            optionalIntegers(item, "passengerIndexes"), optionalIntegers(item, "vehicleIndexes"),
                            null, null, null);
                default:
                    return settlement(agencyRef, item);
            }
        } catch (RuntimeException e) {
            return AgencyRequestDetails.invalid(agencyRef, "Ελλιπές αίτημα: " + e.getMessage());
        }
    }

    private static AgencyRequestDetails reserve(String agencyRef, Map<?, ?> item) {
        Map<?, ?> sailing = object(item.get("sailing"), "sailing");
        List<Accommodation> accommodations = new ArrayList<>();
        for (Object entry : list(item, "accommodations")) {
            Map<?, ?> line = object(entry, "accommodations");
            SeatCategory category = seatCategory(MockReplies.text(line, "category"));
            int perCabin = category == SeatCategory.CABIN_2_BED ? 2 : category == SeatCategory.CABIN_4_BED ? 4 : 1;
            Integer occupants = optionalInteger(line, "occupantsPerCabin");
            if (occupants != null && (occupants < 1 || occupants > perCabin)) {
                throw new IllegalArgumentException("το 'occupantsPerCabin' πρέπει να είναι από 1 ως " + perCabin);
            }
            accommodations.add(new Accommodation(category, positive(line, "quantity"),
                    occupants == null ? perCabin : occupants));
        }
        List<VehicleCount> vehicles = new ArrayList<>();
        for (Object entry : optionalList(item, "vehicles")) {
            Map<?, ?> line = object(entry, "vehicles");
            vehicles.add(new VehicleCount(vehicleCategory(MockReplies.text(line, "category")), positive(line, "quantity")));
        }
        if (accommodations.isEmpty()) {
            throw new IllegalArgumentException("δεν ζητά θέσεις");
        }
        Integer infants = optionalInteger(item, "infantsWithoutSeat");
        if (infants != null && infants < 0) {
            throw new IllegalArgumentException("το 'infantsWithoutSeat' δεν μπορεί να είναι αρνητικό");
        }
        // Το sailingId είναι null όταν το δρομολόγιο δεν υπάρχει στο πρόγραμμα: το απορρίπτει η αλυσίδα ελέγχων.
        return new AgencyRequestDetails(required(agencyRef, "agencyRef"), MockReplies.text(sailing, "sailingId"),
                accommodations, vehicles, infants == null ? 0 : infants, null, null, null, null, null, null, null);
    }

    private static AgencyRequestDetails issue(String agencyRef, Map<?, ?> item) {
        List<Passenger> passengers = new ArrayList<>();
        for (Object entry : list(item, "passengers")) {
            Map<?, ?> p = object(entry, "passengers");
            String fullName = required(MockReplies.text(p, "firstName"), "firstName") + " "
                    + required(MockReplies.text(p, "lastName"), "lastName");
            passengers.add(new Passenger(MockReplies.integer(p, "index"), fullName,
                    date(MockReplies.text(p, "birthDate")), required(MockReplies.text(p, "idDocument"), "idDocument"),
                    passengerCategory(MockReplies.text(p, "discountCategory")), MockReplies.text(p, "discountDocument"),
                    optionalInteger(p, "accommodationIndex"), optionalInteger(p, "cabinNo")));
        }
        List<Vehicle> vehicles = new ArrayList<>();
        for (Object entry : optionalList(item, "vehicles")) {
            Map<?, ?> v = object(entry, "vehicles");
            vehicles.add(new Vehicle(MockReplies.integer(v, "index"), vehicleCategory(MockReplies.text(v, "category")),
                    required(MockReplies.text(v, "plateNumber"), "plateNumber"), MockReplies.integer(v, "driverIndex")));
        }
        if (passengers.isEmpty()) {
            throw new IllegalArgumentException("δεν έχει επιβάτες");
        }
        return new AgencyRequestDetails(required(agencyRef, "agencyRef"), null, null, null, 0, passengers, vehicles,
                null, null, null, null, null);
    }

    private static AgencyRequestDetails settlement(String agencyRef, Map<?, ?> item) {
        Object value = item.get("amount");
        if (!(value instanceof Number)) {
            throw new IllegalArgumentException("λείπει το amount");
        }
        String currency = MockReplies.text(item, "currency");
        if (currency != null && !currency.equals("EUR")) {
            throw new IllegalArgumentException("νόμισμα " + currency + " αντί για EUR");
        }
        // Το SimpleJson δίνει Long ή Double· το BigDecimal.valueOf κρατά τα ψηφία όπως γράφτηκαν.
        BigDecimal amount = (value instanceof Long whole ? BigDecimal.valueOf(whole)
                : BigDecimal.valueOf(((Number) value).doubleValue())).setScale(2, RoundingMode.HALF_UP);
        return new AgencyRequestDetails(agencyRef, null, null, null, 0, null, null, null, null, amount,
                MockReplies.text(item, "paymentReference"), null);
    }

    // ---- αντιστοιχίσεις του Agency Service (πίνακας §2 του οδηγού) ----

    static SeatCategory seatCategory(String value) {
        return switch (String.valueOf(value)) {
            case "DECK" -> SeatCategory.DECK;
            case "SEAT" -> SeatCategory.NUMBERED_SEAT;
            case "CABIN_2" -> SeatCategory.CABIN_2_BED;
            case "CABIN_4" -> SeatCategory.CABIN_4_BED;
            default -> throw new IllegalArgumentException("άγνωστη κατηγορία θέσης " + value);
        };
    }

    static VehicleCategory vehicleCategory(String value) {
        return switch (String.valueOf(value)) {
            case "CAR" -> VehicleCategory.CAR;
            case "MOTO" -> VehicleCategory.MOTORCYCLE;
            case "TRUCK" -> VehicleCategory.TRUCK;
            default -> throw new IllegalArgumentException("άγνωστη κατηγορία οχήματος " + value);
        };
    }

    private static PassengerCategory passengerCategory(String value) {
        if (value == null || value.equals("NONE")) {
            return PassengerCategory.ADULT;
        }
        if (value.equals("RESIDENT")) {
            return PassengerCategory.ISLAND_RESIDENT;
        }
        try {
            return PassengerCategory.valueOf(value);    // INFANT, CHILD, STUDENT, LARGE_FAMILY, DISABLED, ...
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("άγνωστη κατηγορία έκπτωσης " + value);
        }
    }

    // ---- βοηθητικά ----

    private static Map<?, ?> object(Object value, String field) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("λείπει το '" + field + "'");
        }
        return (Map<?, ?>) value;
    }

    private static List<?> list(Map<?, ?> item, String field) {
        return MockReplies.list(item, field);
    }

    private static List<?> optionalList(Map<?, ?> item, String field) {
        return item.get(field) == null ? List.of() : MockReplies.list(item, field);
    }

    private static Integer optionalInteger(Map<?, ?> item, String field) {
        return item.get(field) == null ? null : MockReplies.integer(item, field);
    }

    private static List<Integer> optionalIntegers(Map<?, ?> item, String field) {
        List<Integer> values = new ArrayList<>();
        for (Object value : optionalList(item, field)) {
            if (!(value instanceof Long)) {
                throw new IllegalArgumentException("το '" + field + "' έχει τιμή που δεν είναι ακέραιος");
            }
            values.add(Math.toIntExact((Long) value));
        }
        return values;
    }

    private static int positive(Map<?, ?> item, String field) {
        int value = MockReplies.integer(item, field);
        if (value <= 0) {
            throw new IllegalArgumentException("το '" + field + "' πρέπει να είναι θετικό");
        }
        return value;
    }

    private static String required(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("λείπει το '" + field + "'");
        }
        return value;
    }

    private static LocalDate date(String value) {
        try {
            return LocalDate.parse(required(value, "birthDate"));
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("άκυρη ημερομηνία γέννησης " + value);
        }
    }
}
