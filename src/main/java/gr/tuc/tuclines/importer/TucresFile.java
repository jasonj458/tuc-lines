package gr.tuc.tuclines.importer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ένα αρχείο .DAT μετά τον έλεγχο της δομής του: οι γραμμές δεδομένων, η καθεμία με τον
 * αριθμό της και τα πεδία της ανά όνομα στήλης.
 *
 * <p>Δομή TUCRES v2.3: γραμμή 1 κεφαλίδα {@code #TUCRES v2.3;EXPORT=ΟΝΟΜΑ;ROWS=n;DATE=...},
 * γραμμή 2 τα ονόματα των στηλών, μετά οι γραμμές δεδομένων και τελευταία η {@code #EOF}.</p>
 */
final class TucresFile {

    /** Μία γραμμή δεδομένων. Το {@link #get} δίνει το πεδίο μιας στήλης χωρίς κενά γύρω του. */
    record Row(String file, int line, Map<String, String> values) {

        String get(String column) {
            return values.get(column).strip();
        }

        /** Πρόθεμα μηνύματος, π.χ. {@code PLOIA.DAT γραμμή 4}. */
        String where() {
            return file + " γραμμή " + line;
        }
    }

    private final List<Row> rows;

    private TucresFile(List<Row> rows) {
        this.rows = rows;
    }

    List<Row> rows() {
        return rows;
    }

    /**
     * Ελέγχει τη δομή και χωρίζει τις γραμμές σε πεδία.
     *
     * <p>Λάθος δομής (κεφαλίδα, στήλες, πλήθος γραμμών, {@code #EOF}) σημαίνει ότι το αρχείο
     * δεν μπορεί να διαβαστεί: γράφεται στο {@code errors} και επιστρέφεται {@code null}.
     * Γραμμή με λάθος πλήθος πεδίων γράφεται στο {@code errors} και παραλείπεται.</p>
     *
     * @param fileName π.χ. {@code PLOIA.DAT}
     * @param text     όλο το περιεχόμενο του αρχείου
     * @param columns  τα αναμενόμενα ονόματα στηλών
     * @param errors   η λίστα όπου γράφονται τα σφάλματα
     */
    static TucresFile parse(String fileName, String text, List<String> columns, List<String> errors) {
        // Το text.lines() χωρίζει και σε \r\n (Windows) και σε \n.
        List<String> lines = text.lines().toList();
        String export = fileName.replace(".DAT", "");

        if (lines.isEmpty() || !lines.get(0).replace("\uFEFF", "").startsWith("#TUCRES v2.3;")) {
            errors.add(fileName + ": λείπει η κεφαλίδα #TUCRES v2.3");
            return null;
        }
        Map<String, String> header = new LinkedHashMap<>();
        for (String part : TucresFormat.fields(lines.get(0))) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) {
                header.put(pair[0].strip(), pair[1].strip());
            }
        }
        if (!export.equals(header.get("EXPORT"))) {
            errors.add(fileName + ": η κεφαλίδα γράφει EXPORT=" + header.get("EXPORT") + " αντί για " + export);
            return null;
        }
        int declaredRows;
        try {
            declaredRows = TucresFormat.count(String.valueOf(header.get("ROWS")));
        } catch (IllegalArgumentException e) {
            errors.add(fileName + ": άκυρο ROWS στην κεφαλίδα");
            return null;
        }
        if (lines.size() < 2 || !String.join(";", columns).equals(lines.get(1).strip())) {
            errors.add(fileName + " γραμμή 2: οι στήλες πρέπει να είναι " + String.join(";", columns));
            return null;
        }

        // Οι γραμμές δεδομένων ως το #EOF.
        int eof = -1;
        for (int i = 2; i < lines.size(); i++) {
            if (TucresFormat.isEof(lines.get(i))) {
                eof = i;
                break;
            }
        }
        if (eof < 0) {
            errors.add(fileName + ": λείπει η γραμμή #EOF (το αρχείο είναι κομμένο)");
            return null;
        }
        for (int i = eof + 1; i < lines.size(); i++) {
            if (!lines.get(i).isBlank()) {
                errors.add(fileName + " γραμμή " + (i + 1) + ": υπάρχουν δεδομένα μετά το #EOF");
                return null;
            }
        }
        int dataRows = eof - 2;
        if (dataRows != declaredRows) {
            errors.add(fileName + ": η κεφαλίδα γράφει ROWS=" + declaredRows + " αλλά υπάρχουν " + dataRows
                    + " γραμμές");
            return null;
        }

        List<Row> rows = new ArrayList<>();
        for (int i = 2; i < eof; i++) {
            int lineNumber = i + 1;                      // οι γραμμές μετρούν από το 1
            String[] fields = TucresFormat.fields(lines.get(i));
            if (fields.length != columns.size()) {
                errors.add(fileName + " γραμμή " + lineNumber + ": " + fields.length + " πεδία αντί για "
                        + columns.size());
                continue;
            }
            Map<String, String> values = new LinkedHashMap<>();
            for (int c = 0; c < columns.size(); c++) {
                values.put(columns.get(c), fields[c]);
            }
            rows.add(new Row(fileName, lineNumber, values));
        }
        return new TucresFile(rows);
    }
}
