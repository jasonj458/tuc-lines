package gr.tuc.tuclines.model.network;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Ship {

    private final String shipId;
    private String name;
    private Duration gettingReadyTime;
    private final Object capacitiesLock = new Object();
    private final List<ShipSeatCapacity> seatCapacities = new ArrayList<>();
    private final List<ShipVehicleCapacity> vehicleCapacities = new ArrayList<>();

    public Ship(String shipId, String name, Duration gettingReadyTime) {
        this.shipId = shipId;
        this.name = name;
        this.gettingReadyTime = gettingReadyTime;
    }

    public String getShipId() {
        return shipId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Duration getGettingReadyTime() {
        return gettingReadyTime;
    }

    public void setGettingReadyTime(Duration gettingReadyTime) {
        this.gettingReadyTime = gettingReadyTime;
    }

    public List<ShipSeatCapacity> getSeatCapacities() {
        synchronized (capacitiesLock) {
            return List.copyOf(seatCapacities);
        }
    }

    public void addSeatCapacity(ShipSeatCapacity seatCapacity) {
        Objects.requireNonNull(seatCapacity, "seatCapacity");
        SeatCategory category = Objects.requireNonNull(seatCapacity.getSeatCategory(), "seatCategory");
        synchronized (capacitiesLock) {
            for (ShipSeatCapacity existing : seatCapacities) {
                if (existing == seatCapacity) {
                    return;
                }
                if (existing.getSeatCategory() == category) {
                    throw new IllegalArgumentException("seat capacity already defined for " + category);
                }
            }
            seatCapacities.add(seatCapacity);
        }
    }

    public void removeSeatCapacity(ShipSeatCapacity seatCapacity) {
        if (seatCapacity == null) {
            return;
        }
        synchronized (capacitiesLock) {
            if (!seatCapacities.contains(seatCapacity)) {
                return;
            }
            if (seatCapacities.size() == 1) {
                throw new IllegalStateException("ship must keep at least one seat capacity");
            }
            seatCapacities.remove(seatCapacity);
        }
    }

    public List<ShipVehicleCapacity> getVehicleCapacities() {
        synchronized (capacitiesLock) {
            return List.copyOf(vehicleCapacities);
        }
    }

    public void addVehicleCapacity(ShipVehicleCapacity vehicleCapacity) {
        Objects.requireNonNull(vehicleCapacity, "vehicleCapacity");
        VehicleCategory category = Objects.requireNonNull(vehicleCapacity.getVehicleCategory(), "vehicleCategory");
        synchronized (capacitiesLock) {
            for (ShipVehicleCapacity existing : vehicleCapacities) {
                if (existing == vehicleCapacity) {
                    return;
                }
                if (existing.getVehicleCategory() == category) {
                    throw new IllegalArgumentException("vehicle capacity already defined for " + category);
                }
            }
            vehicleCapacities.add(vehicleCapacity);
        }
    }

    public void removeVehicleCapacity(ShipVehicleCapacity vehicleCapacity) {
        if (vehicleCapacity == null) {
            return;
        }
        synchronized (capacitiesLock) {
            if (!vehicleCapacities.contains(vehicleCapacity)) {
                return;
            }
            if (vehicleCapacities.size() == 1) {
                throw new IllegalStateException("ship must keep at least one vehicle capacity");
            }
            vehicleCapacities.remove(vehicleCapacity);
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
        return shipId != null && Objects.equals(shipId, ship.shipId);
    }

    @Override
    public int hashCode() {
        return shipId == null ? System.identityHashCode(this) : Objects.hash(shipId);
    }
}
