package gr.tuc.tuclines.importer;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;

/**
 * Η μορφή TUCRES v2.3 των αρχείων .DAT του παλιού προγράμματος (getLegacyExport).
 *
 * <p>Πεδία χωρισμένα με {@code ;}, δεκαδικά με κόμμα, ημερομηνίες ΗΗ/ΜΜ/ΕΕΕΕ,
 * λογικές τιμές Ν/Ο και γραμμή {@code #EOF} στο τέλος. Τα δεδομένα μπορεί να είναι
 * ασυνεπή: κάθε μέθοδος πετά {@link IllegalArgumentException} για άκυρη τιμή,
 * ώστε ο importer να παραλείψει και να καταγράψει τη γραμμή.</p>
 */
public final class TucresFormat {

    public static final String SEPARATOR = ";";
    public static final String EOF_MARKER = "#EOF";
    /** STRICT: άκυρη ημερομηνία (π.χ. 31/02) απορρίπτεται αντί να γίνει 28/02. */
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    public static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm")
            .withResolverStyle(ResolverStyle.STRICT);

    private TucresFormat() {
    }

    /** Χωρίζει μια γραμμή στα πεδία της, κρατώντας και τα κενά πεδία στο τέλος. */
    public static String[] fields(String line) {
        return line.split(SEPARATOR, -1);
    }

    /** {@code true} για τη γραμμή τέλους αρχείου. */
    public static boolean isEof(String line) {
        return EOF_MARKER.equals(line.strip());
    }

    /** Δεκαδικός με κόμμα, π.χ. {@code 12,50} → 12.50. */
    public static BigDecimal decimal(String value) {
        String v = value.strip();
        if (v.isEmpty() || v.contains(".")) {
            throw new IllegalArgumentException("Άκυρος δεκαδικός TUCRES: '" + value + "'");
        }
        try {
            return new BigDecimal(v.replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Άκυρος δεκαδικός TUCRES: '" + value + "'", e);
        }
    }

    /** Ημερομηνία ΗΗ/ΜΜ/ΕΕΕΕ. */
    public static LocalDate date(String value) {
        try {
            return LocalDate.parse(value.strip(), DATE);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Άκυρη ημερομηνία TUCRES: '" + value + "'", e);
        }
    }

    /** Λογική τιμή Ν (ναι) ή Ο (όχι), σε ελληνικούς χαρακτήρες. */
    public static boolean yesNo(String value) {
        return switch (value.strip()) {
            case "Ν" -> true;
            case "Ο" -> false;
            default -> throw new IllegalArgumentException("Άκυρη τιμή Ν/Ο: '" + value + "'");
        };
    }

    /** Μη αρνητικός ακέραιος, π.χ. χωρητικότητα ή διάρκεια σε λεπτά. */
    public static int count(String value) {
        String v = value.strip();
        if (!v.matches("\\d{1,9}")) {
            throw new IllegalArgumentException("Άκυρος ακέραιος TUCRES: '" + value + "'");
        }
        return Integer.parseInt(v);
    }

    /** Ώρα ΩΩΛΛ, π.χ. {@code 2100} → 21:00. */
    public static LocalTime time(String value) {
        try {
            return LocalTime.parse(value.strip(), TIME);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Άκυρη ώρα TUCRES: '" + value + "'", e);
        }
    }

    /**
     * Μάσκα ημερών Δευτέρα→Κυριακή, π.χ. {@code 1010101} → {@code "MON,WED,FRI,SUN"}
     * (η μορφή του {@code Route.daysOfWeek}).
     */
    public static String weekdays(String mask) {
        String m = mask.strip();
        if (!m.matches("[01]{7}") || !m.contains("1")) {
            throw new IllegalArgumentException("Άκυρη μάσκα ημερών TUCRES: '" + mask + "'");
        }
        StringBuilder days = new StringBuilder();
        for (DayOfWeek day : DayOfWeek.values()) {          // MONDAY ... SUNDAY, όπως η μάσκα
            if (m.charAt(day.ordinal()) == '1') {
                days.append(days.length() == 0 ? "" : ",").append(day.name(), 0, 3);
            }
        }
        return days.toString();
    }
}
