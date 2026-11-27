package lab.tuclines.model;

/**
 * Ένα δρομολόγιο της TUC Lines (η αποψινή αναχώρηση).
 * Απλοποίηση του εργαστηρίου: οι θέσεις μετρούν συνολικά, όχι ανά κατηγορία,
 * και κάθε εισιτήριο (ακόμη και οχήματος) δεσμεύει μία θέση.
 */
public class Sailing {

	private final String code;      // π.χ. CHQ-PIR
	private final String route;     // π.χ. Χανιά – Πειραιάς
	private final String ship;      // π.χ. Κύδων
	private final double deckFare;  // τιμή καταστρώματος: η βάση για τις άλλες κατηγορίες
	private final int places;       // θέσεις προς πώληση
	private int sold;               // θέσεις που έχουν ήδη πουληθεί

	public Sailing(String code, String route, String ship, double deckFare, int places) {
		this.code = code;
		this.route = route;
		this.ship = ship;
		this.deckFare = deckFare;
		this.places = places;
		this.sold = 0;
	}

	public String getCode() {
		return code;
	}

	public String getRoute() {
		return route;
	}

	public String getShip() {
		return ship;
	}

	public double getDeckFare() {
		return deckFare;
	}

	public int getPlaces() {
		return places;
	}

	public int getSold() {
		return sold;
	}

	public int freePlaces() {
		return places - sold;
	}

	public boolean hasFreePlace() {
		return sold < places;
	}

	/** Δεσμεύει μία θέση. Αν δεν υπάρχει, ρίχνει IllegalStateException. */
	public void sellPlace() {
		if (!hasFreePlace()) {
			throw new IllegalStateException("Δεν υπάρχουν θέσεις στο δρομολόγιο " + route);
		}
		sold++;
	}

	@Override
	public String toString() {
		return route + " (" + ship + ")";
	}
}
