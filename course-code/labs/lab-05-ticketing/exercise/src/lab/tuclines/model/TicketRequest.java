package lab.tuclines.model;

/**
 * Ένα αίτημα έκδοσης εισιτηρίου, όπως φτάνει από ένα κανάλι πώλησης
 * (web, εκδοτήριο λιμανιού, πρακτορείο).
 *
 * Κατηγορίες: DECK, SEAT, CABIN2, CABIN4, CAR.
 * Το detail είναι η πινακίδα για τα οχήματα, αλλιώς null.
 */
public class TicketRequest {

	private final String category;
	private final String sailingCode;
	private final String passenger;
	private final String detail;

	public TicketRequest(String category, String sailingCode, String passenger, String detail) {
		this.category = category;
		this.sailingCode = sailingCode;
		this.passenger = passenger;
		this.detail = detail;
	}

	public TicketRequest(String category, String sailingCode, String passenger) {
		this(category, sailingCode, passenger, null);
	}

	public String getCategory() {
		return category;
	}

	public String getSailingCode() {
		return sailingCode;
	}

	public String getPassenger() {
		return passenger;
	}

	public String getDetail() {
		return detail;
	}

	@Override
	public String toString() {
		return category + " " + sailingCode + " " + passenger + (detail == null ? "" : " " + detail);
	}
}
