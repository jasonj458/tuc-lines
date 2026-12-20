package gr.tuc.tuclines.importer;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Το αποτέλεσμα μιας εισαγωγής.
 *
 * @param imported πόσα αντικείμενα αποθηκεύτηκαν ανά είδος (κενό αν υπήρξαν σφάλματα)
 * @param errors   τα σφάλματα, π.χ. {@code PLOIA.DAT γραμμή 4: IX: Άκυρος ακέραιος TUCRES: 'x'}
 * @param warnings οι ασυνέπειες που δεν εμπόδισαν την εισαγωγή
 */
public record ImportReport(Map<String, Integer> imported, List<String> errors, List<String> warnings) {

    public ImportReport {
        imported = Collections.unmodifiableMap(new LinkedHashMap<>(imported));   // κρατά τη σειρά
        errors = List.copyOf(errors);
        warnings = List.copyOf(warnings);
    }

    /** {@code true} αν δεν υπήρξε σφάλμα και άρα αποθηκεύτηκαν όλα. */
    public boolean succeeded() {
        return errors.isEmpty();
    }

    /** Κείμενο για την οθόνη του διαχειριστή ή την κονσόλα. */
    public String summary() {
        StringBuilder text = new StringBuilder();
        text.append(succeeded() ? "Η εισαγωγή ολοκληρώθηκε.\n" : "Η εισαγωγή απέτυχε· δεν αποθηκεύτηκε τίποτα.\n");
        imported.forEach((kind, count) -> text.append("  ").append(kind).append(": ").append(count).append('\n'));
        if (!errors.isEmpty()) {
            text.append("Σφάλματα (").append(errors.size()).append("):\n");
            errors.forEach(error -> text.append("  ").append(error).append('\n'));
        }
        if (!warnings.isEmpty()) {
            text.append("Προειδοποιήσεις (").append(warnings.size()).append("):\n");
            warnings.forEach(warning -> text.append("  ").append(warning).append('\n'));
        }
        return text.toString();
    }
}
