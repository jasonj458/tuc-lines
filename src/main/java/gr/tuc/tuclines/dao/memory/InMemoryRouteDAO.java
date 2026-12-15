package gr.tuc.tuclines.dao.memory;

import java.util.Objects;

import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.model.network.Route;

/** In-memory {@link RouteDAO}. */
final class InMemoryRouteDAO extends InMemoryDAO<Route> implements RouteDAO {

    @Override
    public synchronized void save(String id, Route route) {
        Objects.requireNonNull(route, "entity");
        if (route.getRouteTariffs().isEmpty()) {
            throw new IllegalStateException("route must define at least one tariff");
        }
        super.save(id, route);
    }
}
