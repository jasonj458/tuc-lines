package lab.tuclines.model;

/**
 * Ένα εισιτήριο της TUC Lines. Κάθε κατηγορία (κατάστρωμα, αριθμημένη θέση,
 * καμπίνα, όχημα) είναι υποκλάση με δικό της υπολογισμό τιμής.
 */
public abstract class Ticket {

	private int number;               // αριθμός εισιτηρίου: τον δίνει το γραφείο κρατήσεων
	private final String passenger;
	private final Sailing sailing;

	protected Ticket(String passenger, Sailing sailing) {
		this.passenger = passenger;
		this.sailing = sailing;
	}

	/** Το όνομα της κατηγορίας, όπως τυπώνεται στο εισιτήριο (π.χ. "Deck"). */
	public abstract String category();

	/** Η τιμή του εισιτηρίου σε ευρώ. */
	public abstract double price();

	public int getNumber() {
		return number;
	}

	public void setNumber(int number) {
		this.number = number;
	}

	public String getPassenger() {
		return passenger;
	}

	public Sailing getSailing() {
		return sailing;
	}

	@Override
	public String toString() {
		return String.format("#%-3d %-8s %-22s %-24s %8.2f €",
				number, category(), sailing.getRoute(), passenger, price());
	}
}
