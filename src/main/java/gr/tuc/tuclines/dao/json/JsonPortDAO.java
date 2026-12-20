package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import gr.tuc.tuclines.interfaces.PortDAO;
import gr.tuc.tuclines.model.network.Port;

/**
 * Λιμάνια στο {@code ports.json}. Τα δελτία καιρού δεν αποθηκεύονται εδώ: ανήκουν
 * στην εκτέλεση της προσομοίωσης και έρχονται ξανά από την υπηρεσία καιρού.
 */
final class JsonPortDAO extends JsonDAO<Port> implements PortDAO {

    JsonPortDAO(Path file) {
        super(file);
        load();
    }

    @Override
    protected String entityId(Port port) {
        return port.getPortCode();
    }

    @Override
    protected Map<String, Object> toJson(Port port) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("portCode", port.getPortCode());
        json.put("name", port.getName());
        json.put("location", port.getLocation());
        json.put("portFee", decimal(port.getPortFee()));
        return json;
    }

    @Override
    protected Port fromJson(Map<String, Object> json) {
        return new Port(text(json, "portCode"), text(json, "name"), text(json, "location"),
                decimal(json, "portFee"));
    }
}
