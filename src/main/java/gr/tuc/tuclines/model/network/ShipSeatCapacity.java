package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

public class ShipSeatCapacity {

    private final SeatCategory seatCategory;
    private Integer totalSeats;
    private Ship owner;

    public ShipSeatCapacity(SeatCategory seatCategory, Integer totalSeats) {
        this.seatCategory = Require.present(seatCategory, "seatCategory");
        this.totalSeats = Require.present(totalSeats, "totalSeats");
    }

    public SeatCategory getSeatCategory() {
        return seatCategory;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = Require.present(totalSeats, "totalSeats");
    }

    /** Package-private ownership state; access is guarded by {@link CompositionOwnership#LOCK}. */
    Ship getOwner() {
        return owner;
    }

    void setOwner(Ship owner) {
        this.owner = owner;
    }
}
