package gr.tuc.tuclines.dao.memory;

import java.util.Objects;

import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.model.network.Ship;

/** In-memory {@link ShipDAO}. */
final class InMemoryShipDAO extends InMemoryDAO<Ship> implements ShipDAO {

    @Override
    public synchronized void save(String id, Ship ship) {
        Objects.requireNonNull(ship, "entity");
        ship.validate();
        super.save(id, ship);
    }
}
