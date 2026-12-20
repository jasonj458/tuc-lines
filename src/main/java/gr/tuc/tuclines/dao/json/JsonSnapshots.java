package gr.tuc.tuclines.dao.json;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.function.Function;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;

/** Αποθηκεύει αμετάβλητες εγγραφές, με ημερομηνίες και ποσά σε μορφή κειμένου. */
final class JsonSnapshots<T> extends JsonDAO<T> {
    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapter(LocalDate.class, (JsonSerializer<LocalDate>) (value, type, context) ->
                    new JsonPrimitive(value.toString()))
            .registerTypeAdapter(LocalDate.class, (JsonDeserializer<LocalDate>) (json, type, context) ->
                    LocalDate.parse(json.getAsString()))
            .registerTypeAdapter(LocalDateTime.class, (JsonSerializer<LocalDateTime>) (value, type, context) ->
                    new JsonPrimitive(value.toString()))
            .registerTypeAdapter(LocalDateTime.class, (JsonDeserializer<LocalDateTime>) (json, type, context) ->
                    LocalDateTime.parse(json.getAsString()))
            .registerTypeAdapter(BigDecimal.class, (JsonSerializer<BigDecimal>) (value, type, context) ->
                    new JsonPrimitive(value.toPlainString()))
            .create();

    private final Class<T> type;
    private final Function<T, String> id;

    JsonSnapshots(Path file, Class<T> type, Function<T, String> id) {
        super(file);
        this.type = type;
        this.id = id;
        load();
    }

    @Override
    protected String entityId(T entity) {
        return id.apply(entity);
    }

    @Override
    protected Map<String, Object> toJson(T entity) {
        return Map.of("data", GSON.toJsonTree(entity));
    }

    @Override
    protected T fromJson(Map<String, Object> json) {
        return GSON.fromJson(GSON.toJsonTree(object(json.get("data"), "data")), type);
    }
}
