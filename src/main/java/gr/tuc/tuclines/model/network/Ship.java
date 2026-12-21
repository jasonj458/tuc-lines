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
        this.gettingReadyTime = requireNonNegative(gettingReadyTime);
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
        this.gettingReadyTime = requireNonNegative(gettingReadyTime);
    }

    private static Duration requireNonNegative(Duration duration) {
        Duration present = Require.present(duration, "gettingReadyTime");
        if (present.isNegative()) {
            throw new IllegalArgumentException("gettingReadyTime must not be negative");
        }
        return present;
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

    /**
     * Checks the {@code 1..*} multiplicities of Fig. 8.1: a ship must have at least one
     * {@link ShipSeatCapacity} and at least one {@link ShipVehicleCapacity}.
     *
     * <p>A ship is built step by step (constructor, then {@code add*}), so it may be
     * incomplete while it is being assembled. This method is the single place that
     * decides whether it is complete; every {@code ShipDAO} implementation calls it
     * before storing the ship. The {@code remove*} methods keep a complete ship complete.
     *
     * @throws IllegalStateException if a required child collection is empty
     */
    public void validate() {
        synchronized (CompositionOwnership.LOCK) {
            if (seatCapacities.isEmpty()) {
                throw new IllegalStateException("ship " + shipId + " must define at least one seat capacity");
            }
            if (vehicleCapacities.isEmpty()) {
                throw new IllegalStateException("ship " + shipId + " must define at least one vehicle capacity");
            }
        }
    }

    /** Αλλάζει τις προδιαγραφές χωρίς να αποσυνδέει γραμμές και δρομολόγια από το πλοίο. */
    public void applySpecifications(Ship specification) {
        specification.validate();
        synchronized (CompositionOwnership.LOCK) {
            var seats = specification.getSeatCapacities().stream()
                    .map(capacity -> new ShipSeatCapacity(capacity.getSeatCategory(), capacity.getTotalSeats())).toList();
            var vehicles = specification.getVehicleCapacities().stream()
                    .map(capacity -> new ShipVehicleCapacity(capacity.getVehicleCategory(), capacity.getTotalSpots())).toList();
            setName(specification.getName());
            setGettingReadyTime(specification.getGettingReadyTime());
            seatCapacities.forEach(capacity -> capacity.setOwner(null));
            vehicleCapacities.forEach(capacity -> capacity.setOwner(null));
            seatCapacities.clear();
            vehicleCapacities.clear();
            seats.forEach(this::addSeatCapacity);
            vehicles.forEach(this::addVehicleCapacity);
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
