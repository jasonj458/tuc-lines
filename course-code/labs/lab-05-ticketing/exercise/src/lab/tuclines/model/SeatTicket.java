package lab.tuclines.model;

/** Αριθμημένη θέση: κατάστρωμα + 12 €. */
public class SeatTicket extends Ticket {

	public SeatTicket(String passenger, Sailing sailing) {
		super(passenger, sailing);
	}

	@Override
	public String category() {
		return "Seat";
	}

	@Override
	public double price() {
		return getSailing().getDeckFare() + 12.0;
	}
}
