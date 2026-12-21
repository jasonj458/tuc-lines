package gr.tuc.tuclines.dao.json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;

/**
 * Κοινή βάση των JSON DAO (μοτίβο DAO).
 *
 * <p>Οι οντότητες κρατιούνται στη μνήμη, ώστε τα services να μοιράζονται τα ίδια αντικείμενα.
 * Κάθε {@code save}/{@code delete} ξαναγράφει ολόκληρο το αρχείο (write-through), οπότε το αρχείο
 * έχει πάντα την τελευταία κατάσταση. Το αρχείο είναι ένα JSON αντικείμενο
 * {@code {"κλειδί": {...πεδία...}}}, μία οντότητα ανά γραμμή, με τη σειρά εισαγωγής.</p>
 *
 * <p>Κάθε υποκλάση λέει μόνο πώς γίνεται μια οντότητα JSON ({@link #toJson}) και πίσω
 * ({@link #fromJson}), και καλεί {@link #load()} στο τέλος του constructor της.</p>
 *
 * @param <T> ο τύπος της οντότητας
 */
abstract class JsonDAO<T> {

    /**
     * Gson: γράφει και τα {@code null} πεδία και διαβάζει τους ακέραιους ως {@link Long}
     * (αλλιώς θα γίνονταν όλοι double). Τα JSON αντικείμενα διαβάζονται ως Map με τη σειρά τους.
     */
    private static final Gson GSON = new GsonBuilder()
            .serializeNulls()
            .disableHtmlEscaping()
            .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
            .create();

    private final Path file;
    private final Map<String, T> store = new LinkedHashMap<>();

    JsonDAO(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    /** Μετατρέπει την οντότητα σε JSON πεδία (String, Number, Boolean, Map, List ή null). */
    protected abstract Map<String, Object> toJson(T entity);

    /** Δημιουργεί ξανά την οντότητα από τα JSON πεδία που έγραψε το {@link #toJson}. */
    protected abstract T fromJson(Map<String, Object> json);

    /** Έλεγχος πριν την αποθήκευση· οι υποκλάσεις τον αλλάζουν όπου χρειάζεται. */
    protected void check(T entity) {
    }

    /** Αναγνωριστικό της οντότητας για έλεγχο συμφωνίας με το κλειδί του DAO. */
    protected String entityId(T entity) {
        return null;
    }

    private void checkKeyMatchesEntity(String id, T entity) {
        String ownId = entityId(entity);
        if (ownId != null && !id.equals(ownId)) {
            throw new IllegalArgumentException("το κλειδί '" + id + "' δεν ταιριάζει με το '" + ownId + "'");
        }
    }

    /** Διαβάζει το αρχείο, αν υπάρχει. Άκυρο αρχείο σταματά την εκκίνηση με σαφές μήνυμα. */
    protected final synchronized void load() {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Object root = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Object.class);
            for (Map.Entry<String, Object> entry : object(root, file.getFileName().toString()).entrySet()) {
                T entity = fromJson(object(entry.getValue(), entry.getKey()));
                checkKeyMatchesEntity(entry.getKey(), entity);
                check(entity);            // ίδιοι κανόνες με το save: άκυρη εγγραφή δεν φορτώνεται
                store.put(entry.getKey(), entity);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Δεν διαβάζεται το " + file, e);
        } catch (RuntimeException e) {
            throw new IllegalStateException("Άκυρο αρχείο " + file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    public synchronized Optional<T> findById(String id) {
        requireId(id);
        return Optional.ofNullable(store.get(id));
    }

    public synchronized List<T> findAll() {
        return List.copyOf(store.values());
    }

    public synchronized void save(String id, T entity) {
        requireId(id);
        Objects.requireNonNull(entity, "entity");
        checkKeyMatchesEntity(id, entity);
        check(entity);
        Map<String, T> next = new LinkedHashMap<>(store);
        next.put(id, entity);
        write(next);            // πρώτα το αρχείο: αν αποτύχει, η μνήμη μένει όπως ήταν
        store.put(id, entity);
    }

    public synchronized void delete(String id) {
        requireId(id);
        if (!store.containsKey(id)) {
            return;
        }
        Map<String, T> next = new LinkedHashMap<>(store);
        next.remove(id);
        write(next);
        store.remove(id);
    }

    /**
     * Γράφει σε προσωρινό αρχείο και μετά το μετονομάζει, ώστε να μη μείνει μισό αρχείο.
     * Το {@code createTempFile} δίνει κάθε φορά νέο, μοναδικό αρχείο.
     */
    private void write(Map<String, T> entities) {
        StringBuilder text = new StringBuilder("{\n");
        int i = 0;
        for (Map.Entry<String, T> entry : entities.entrySet()) {
            text.append("  ").append(GSON.toJson(entry.getKey())).append(": ")
                    .append(GSON.toJson(toJson(entry.getValue())));
            text.append(++i < entities.size() ? ",\n" : "\n");
        }
        text.append("}\n");
        Path temp = null;
        try {
            temp = Files.createTempFile(file.toAbsolutePath().getParent(), file.getFileName().toString(), ".tmp");
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Δεν γράφεται το " + file, e);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private static void requireId(String id) {
        if (Objects.requireNonNull(id, "id").isBlank()) {
            throw new IllegalArgumentException("Empty DAO key");
        }
    }

    // ---- Βοηθητικά για την ανάγνωση πεδίων: σαφές μήνυμα αντί για ClassCastException ----

    @SuppressWarnings("unchecked")
    static Map<String, Object> object(Object value, String field) {
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("το '" + field + "' δεν είναι αντικείμενο");
        }
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    static List<Object> list(Map<String, Object> json, String field) {
        Object value = json.get(field);
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("το '" + field + "' δεν είναι λίστα");
        }
        return (List<Object>) value;
    }

    /** Κείμενο ή {@code null}. */
    static String text(Map<String, Object> json, String field) {
        Object value = json.get(field);
        if (value != null && !(value instanceof String)) {
            throw new IllegalArgumentException("το '" + field + "' δεν είναι κείμενο");
        }
        return (String) value;
    }

    /** Ακέραιος (υποχρεωτικός). */
    static int integer(Map<String, Object> json, String field) {
        Object value = json.get(field);
        if (!(value instanceof Long)) {
            throw new IllegalArgumentException("το '" + field + "' δεν είναι ακέραιος");
        }
        return Math.toIntExact((Long) value);
    }

    /** Λογική τιμή ή {@code null}. */
    static Boolean bool(Map<String, Object> json, String field) {
        Object value = json.get(field);
        if (value != null && !(value instanceof Boolean)) {
            throw new IllegalArgumentException("το '" + field + "' δεν είναι true/false");
        }
        return (Boolean) value;
    }

    /** Ποσά και ποσοστά γράφονται ως κείμενο (π.χ. "12.50"), ώστε να μη χαθεί ακρίβεια σε double. */
    static String decimal(BigDecimal amount) {
        return amount == null ? null : amount.toPlainString();
    }

    static BigDecimal decimal(Map<String, Object> json, String field) {
        String value = text(json, field);
        return value == null ? null : new BigDecimal(value);
    }
}
