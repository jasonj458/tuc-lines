package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import gr.tuc.tuclines.interfaces.PortDAO;
import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.TariffCategoryType;

/**
 * Γραμμές (πρότυπα δρομολογίων) στο {@code routes.json}, μαζί με τον τιμοκατάλογό τους.
 *
 * <p>Τα λιμάνια και το πλοίο γράφονται με τον κωδικό τους και στη φόρτωση βρίσκονται
 * στα αντίστοιχα DAO, ώστε η γραμμή να δείχνει στα <em>ίδια</em> αντικείμενα με όλο το σύστημα.
 * Τα δρομολόγια (Trip) δεν γράφονται εδώ· δημιουργούνται από τη γραμμή για την περίοδο
 * της προσομοίωσης.</p>
 */
final class JsonRouteDAO extends JsonDAO<Route> implements RouteDAO {

    private final PortDAO ports;
    private final ShipDAO ships;

    JsonRouteDAO(Path file, PortDAO ports, ShipDAO ships) {
        super(file);
        this.ports = ports;
        this.ships = ships;
        load();
    }

    /**
     * Γραμμή χωρίς τιμές δεν αποθηκεύεται (όπως στο in-memory DAO). Επίσης τα λιμάνια
     * και το πλοίο πρέπει να είναι τα ίδια αντικείμενα με αυτά των DAO τους (άρα αποθηκευμένα
     * πρώτα), αλλιώς η γραμμή θα έδειχνε σε αντίγραφο ή το αρχείο δεν θα φορτωνόταν.
     */
    @Override
    protected String entityId(Route route) {
        return route.getRouteCode();
    }

    @Override
    protected void check(Route route) {
        route.validate();
        if (port(route.getDeparturePort().getPortCode()) != route.getDeparturePort()
                || port(route.getArrivalPort().getPortCode()) != route.getArrivalPort()
                || ship(route.getDefaultShip().getShipId()) != route.getDefaultShip()) {
            throw new IllegalArgumentException("route " + route.getRouteCode()
                    + " must use the stored port and ship objects");
        }
    }

    @Override
    protected Map<String, Object> toJson(Route route) {
        List<Object> tariffs = new ArrayList<>();
        for (RouteTariff tariff : route.getRouteTariffs()) {
            Map<String, Object> json = new LinkedHashMap<>();
            json.put("type", tariff.getCategoryType().name());
            json.put("category", tariff.getCategoryName());
            json.put("season", tariff.getSeason().name());
            json.put("basePrice", decimal(tariff.getBasePrice()));
            json.put("residentDiscountPct", decimal(tariff.getResidentDiscountPct()));
            tariffs.add(json);
        }
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("routeCode", route.getRouteCode());
        json.put("departureTime", route.getDepartureTime().toString());     // π.χ. "21:00"
        json.put("durationMinutes", route.getDuration().toMinutes());
        json.put("daysOfWeek", route.getDaysOfWeek());
        json.put("validFrom", route.getValidFrom().toString());                // π.χ. "2027-06-01"
        json.put("validTo", route.getValidTo().toString());
        json.put("isActive", route.getIsActive());
        json.put("departurePort", route.getDeparturePort().getPortCode());
        json.put("arrivalPort", route.getArrivalPort().getPortCode());
        json.put("defaultShip", route.getDefaultShip().getShipId());
        json.put("tariffs", tariffs);
        return json;
    }

    @Override
    protected Route fromJson(Map<String, Object> json) {
        int durationMinutes = integer(json, "durationMinutes");
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("το 'durationMinutes' πρέπει να είναι θετικό");
        }
        Route route = new Route(text(json, "routeCode"),
                LocalTime.parse(text(json, "departureTime")),
                Duration.ofMinutes(durationMinutes),
                text(json, "daysOfWeek"),
                LocalDate.parse(text(json, "validFrom")),
                LocalDate.parse(text(json, "validTo")),
                bool(json, "isActive"),
                port(text(json, "departurePort")),
                port(text(json, "arrivalPort")),
                ship(text(json, "defaultShip")));
        for (Object item : list(json, "tariffs")) {
            Map<String, Object> tariff = object(item, "tariffs");
            route.addRouteTariff(new RouteTariff(
                    TariffCategoryType.valueOf(text(tariff, "type")),
                    text(tariff, "category"),
                    Season.valueOf(text(tariff, "season")),
                    decimal(tariff, "basePrice"),
                    decimal(tariff, "residentDiscountPct")));
        }
        return route;
    }

    private Port port(String code) {
        return ports.findById(code)
                .orElseThrow(() -> new IllegalArgumentException("άγνωστο λιμάνι " + code));
    }

    private Ship ship(String id) {
        return ships.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("άγνωστο πλοίο " + id));
    }
}
