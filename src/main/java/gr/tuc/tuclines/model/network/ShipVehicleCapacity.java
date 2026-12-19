package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

public class ShipVehicleCapacity {

    private final VehicleCategory vehicleCategory;
    private Integer totalSpots;
    private Ship owner;

    public ShipVehicleCapacity(VehicleCategory vehicleCategory, Integer totalSpots) {
        this.vehicleCategory = Require.present(vehicleCategory, "vehicleCategory");
        this.totalSpots = Require.present(totalSpots, "totalSpots");
    }

    public VehicleCategory getVehicleCategory() {
        return vehicleCategory;
    }

    public Integer getTotalSpots() {
        return totalSpots;
    }

    public void setTotalSpots(Integer totalSpots) {
        this.totalSpots = Require.present(totalSpots, "totalSpots");
    }

    /** Package-private ownership state; access is guarded by {@link CompositionOwnership#LOCK}. */
    Ship getOwner() {
        return owner;
    }

    void setOwner(Ship owner) {
        this.owner = owner;
    }
}
