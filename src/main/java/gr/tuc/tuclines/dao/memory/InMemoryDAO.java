package gr.tuc.tuclines.dao.memory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Κοινή αποθήκη στη μνήμη για τα in-memory DAO· διατηρεί τη σειρά εισαγωγής.
 *
 * @param <T> ο τύπος της οντότητας
 */
class InMemoryDAO<T> {

    private final Map<String, T> store = new LinkedHashMap<>();

    /** Επιστρέφει την οντότητα με κλειδί {@code id}, αν υπάρχει. */
    public Optional<T> findById(String id) {
        Objects.requireNonNull(id, "id");
        return Optional.ofNullable(store.get(id));
    }

    /** Επιστρέφει όλες τις οντότητες με τη σειρά εισαγωγής. */
    public List<T> findAll() {
        return List.copyOf(store.values());
    }

    /** Αποθηκεύει ή αντικαθιστά την οντότητα με κλειδί {@code id}. */
    public void save(String id, T entity) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entity, "entity");
        store.put(id, entity);
    }

    /** Διαγράφει την οντότητα με κλειδί {@code id}, αν υπάρχει. */
    public void delete(String id) {
        Objects.requireNonNull(id, "id");
        store.remove(id);
    }
}
