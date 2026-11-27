package lab.tuclines.model;

/** Καμπίνα 2 ή 4 κλινών: τιμή ανά καμπίνα (4,5 ή 6,5 φορές το κατάστρωμα). */
public class CabinTicket extends Ticket {

	private final int beds;

	public CabinTicket(String passenger, Sailing sailing, int beds) {
		super(passenger, sailing);
		this.beds = beds;
	}

	public int getBeds() {
		return beds;
	}

	@Override
	public String category() {
		return "Cabin" + beds;
	}

	@Override
	public double price() {
		double factor = (beds == 2) ? 4.5 : 6.5;
		return getSailing().getDeckFare() * factor;
	}
}
