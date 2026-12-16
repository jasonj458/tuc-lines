package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Ship {

    private final String shipId;
    private String name;
    private Duration gettingReadyTime;
    private final List<ShipSeatCapacity> seatCapacities = new ArrayList<>();
    private final List<ShipVehicleCapacity> vehicleCapacities = new ArrayList<>();

    public Ship(String shipId, String name, Duration gettingReadyTime) {
        this.shipId = Require.text(shipId, "shipId");
        this.name = Require.text(name, "name");
        this.gettingReadyTime = Require.present(gettingReadyTime, "gettingReadyTime");
    }

    public String getShipId() {
        return shipId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Require.text(name, "name");
    }

    public Duration getGettingReadyTime() {
        return gettingReadyTime;
    }

    public void setGettingReadyTime(Duration gettingReadyTime) {
        this.gettingReadyTime = Require.present(gettingReadyTime, "gettingReadyTime");
    }

    public List<ShipSeatCapacity> getSeatCapacities() {
        synchronized (CompositionOwnership.LOCK) {
            return List.copyOf(seatCapacities);
        }
    }

    public void addSeatCapacity(ShipSeatCapacity seatCapacity) {
        Objects.requireNonNull(seatCapacity, "seatCapacity");
        SeatCategory category = seatCapacity.getSeatCategory();
        synchronized (CompositionOwnership.LOCK) {
            Ship owner = seatCapacity.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalStateException("seat capacity already belongs to another ship");
            }
            for (ShipSeatCapacity existing : seatCapacities) {
                if (existing == seatCapacity) {
                    return;
                }
                if (existing.getSeatCategory() == category) {
                    throw new IllegalArgumentException("seat capacity already defined for " + category);
                }
            }
            seatCapacity.setOwner(this);
            seatCapacities.add(seatCapacity);
        }
    }

    public void removeSeatCapacity(ShipSeatCapacity seatCapacity) {
        if (seatCapacity == null) {
            return;
        }
        synchronized (CompositionOwnership.LOCK) {
            if (seatCapacity.getOwner() != this || !seatCapacities.contains(seatCapacity)) {
                return;
            }
            if (seatCapacities.size() == 1) {
                throw new IllegalStateException("ship must keep at least one seat capacity");
            }
            seatCapacities.remove(seatCapacity);
            seatCapacity.setOwner(null);
        }
    }

    public List<ShipVehicleCapacity> getVehicleCapacities() {
        synchronized (CompositionOwnership.LOCK) {
            return List.copyOf(vehicleCapacities);
        }
    }

    public void addVehicleCapacity(ShipVehicleCapacity vehicleCapacity) {
        Objects.requireNonNull(vehicleCapacity, "vehicleCapacity");
        VehicleCategory category = vehicleCapacity.getVehicleCategory();
        synchronized (CompositionOwnership.LOCK) {
            Ship owner = vehicleCapacity.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalStateException("vehicle capacity already belongs to another ship");
            }
            for (ShipVehicleCapacity existing : vehicleCapacities) {
                if (existing == vehicleCapacity) {
                    return;
                }
                if (existing.getVehicleCategory() == category) {
                    throw new IllegalArgumentException("vehicle capacity already defined for " + category);
                }
            }
            vehicleCapacity.setOwner(this);
            vehicleCapacities.add(vehicleCapacity);
        }
    }

    public void removeVehicleCapacity(ShipVehicleCapacity vehicleCapacity) {
        if (vehicleCapacity == null) {
            return;
        }
        synchronized (CompositionOwnership.LOCK) {
            if (vehicleCapacity.getOwner() != this || !vehicleCapacities.contains(vehicleCapacity)) {
                return;
            }
            if (vehicleCapacities.size() == 1) {
                throw new IllegalStateException("ship must keep at least one vehicle capacity");
            }
            vehicleCapacities.remove(vehicleCapacity);
            vehicleCapacity.setOwner(null);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Ship ship = (Ship) o;
        return shipId.equals(ship.shipId);
    }

    @Override
    public int hashCode() {
        return shipId.hashCode();
    }
}
