package gr.tuc.tuclines.dao.memory;

import java.util.Objects;

import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.model.network.Route;

/** In-memory {@link RouteDAO}. */
final class InMemoryRouteDAO extends InMemoryDAO<Route> implements RouteDAO {

    @Override
    public synchronized void save(String id, Route route) {
        Objects.requireNonNull(route, "entity");
        route.validate();
        super.save(id, route);
    }
}
