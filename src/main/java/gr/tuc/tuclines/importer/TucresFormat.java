package gr.tuc.tuclines.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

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
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu");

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
}
