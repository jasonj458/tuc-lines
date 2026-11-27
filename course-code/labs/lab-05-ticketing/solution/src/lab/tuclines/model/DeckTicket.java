package lab.tuclines.model;

/** Εισιτήριο καταστρώματος: η βασική τιμή του δρομολογίου. */
public class DeckTicket extends Ticket {

	public DeckTicket(String passenger, Sailing sailing) {
		super(passenger, sailing);
	}

	@Override
	public String category() {
		return "Deck";
	}

	@Override
	public double price() {
		return getSailing().getDeckFare();
	}
}
