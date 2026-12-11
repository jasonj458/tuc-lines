package gr.tuc.tuclines.model.network;

public class ShipSeatCapacity {

    private final SeatCategory seatCategory;
    private Integer totalSeats;

    public ShipSeatCapacity() {
        this(null, null);
    }

    public ShipSeatCapacity(SeatCategory seatCategory, Integer totalSeats) {
        this.seatCategory = seatCategory;
        this.totalSeats = totalSeats;
    }

    public SeatCategory getSeatCategory() {
        return seatCategory;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = totalSeats;
    }
}
