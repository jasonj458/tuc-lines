package lab.tuclines.model;

/** Εισιτήριο ΙΧ αυτοκινήτου: 2,4 φορές το κατάστρωμα. Χρειάζεται πινακίδα. */
public class VehicleTicket extends Ticket {

	private final String plate;

	public VehicleTicket(String passenger, Sailing sailing, String plate) {
		super(passenger, sailing);
		this.plate = plate;
	}

	public String getPlate() {
		return plate;
	}

	@Override
	public String category() {
		return "Car";
	}

	@Override
	public double price() {
		return getSailing().getDeckFare() * 2.4;
	}

	@Override
	public String toString() {
		return super.toString() + "  [" + plate + "]";
	}
}
