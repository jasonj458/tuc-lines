package lab.tuclines.model;

/** Βήμα 1γ: εισιτήριο μοτοσυκλέτας, 0,75 φορές το κατάστρωμα. Χρειάζεται πινακίδα. */
public class MotoTicket extends Ticket {

	private final String plate;

	public MotoTicket(String passenger, Sailing sailing, String plate) {
		super(passenger, sailing);
		this.plate = plate;
	}

	public String getPlate() {
		return plate;
	}

	@Override
	public String category() {
		return "Moto";
	}

	@Override
	public double price() {
		return getSailing().getDeckFare() * 0.75;
	}

	@Override
	public String toString() {
		return super.toString() + "  [" + plate + "]";
	}
}
