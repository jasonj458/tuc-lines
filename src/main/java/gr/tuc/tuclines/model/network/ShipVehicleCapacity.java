package gr.tuc.tuclines.model.network;

public class ShipVehicleCapacity {

    private final VehicleCategory vehicleCategory;
    private Integer totalSpots;

    public ShipVehicleCapacity() {
        this(null, null);
    }

    public ShipVehicleCapacity(VehicleCategory vehicleCategory, Integer totalSpots) {
        this.vehicleCategory = vehicleCategory;
        this.totalSpots = totalSpots;
    }

    public VehicleCategory getVehicleCategory() {
        return vehicleCategory;
    }

    public Integer getTotalSpots() {
        return totalSpots;
    }

    public void setTotalSpots(Integer totalSpots) {
        this.totalSpots = totalSpots;
    }
}
