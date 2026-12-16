package gr.tuc.tuclines.dao.memory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Κοινή αποθήκη στη μνήμη για τα in-memory DAO· διατηρεί τη σειρά εισαγωγής.
 * Κάθε λειτουργία είναι ατομική. Οι επιστρεφόμενες οντότητες παραμένουν κοινές αναφορές.
 *
 * @param <T> ο τύπος της οντότητας
 */
class InMemoryDAO<T> {

    private static void requireId(String id) {
        if (Objects.requireNonNull(id, "id").isBlank()) {
            throw new IllegalArgumentException("Empty DAO key");
        }
    }

    private final Map<String, T> store = new LinkedHashMap<>();

    /** Επιστρέφει την οντότητα με κλειδί {@code id}, αν υπάρχει. */
    public synchronized Optional<T> findById(String id) {
        requireId(id);
        return Optional.ofNullable(store.get(id));
    }

    /** Επιστρέφει όλες τις οντότητες με τη σειρά εισαγωγής. */
    public synchronized List<T> findAll() {
        return List.copyOf(store.values());
    }

    /** Επιστρέφει όλα τα ζεύγη κλειδιού και οντότητας με τη σειρά εισαγωγής. */
    synchronized List<Map.Entry<String, T>> findAllEntries() {
        return store.entrySet().stream().<Map.Entry<String, T>>map(e -> Map.entry(e.getKey(), e.getValue())).toList();
    }

    /** Αποθηκεύει ή αντικαθιστά την οντότητα με κλειδί {@code id}. */
    public synchronized void save(String id, T entity) {
        requireId(id);
        Objects.requireNonNull(entity, "entity");
        store.put(id, entity);
    }

    /** Διαγράφει την οντότητα με κλειδί {@code id}, αν υπάρχει. */
    public synchronized void delete(String id) {
        requireId(id);
        store.remove(id);
    }
}
