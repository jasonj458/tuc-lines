package lab.tuclines.model;

/**
 * Factory: το ΜΟΝΑΔΙΚΟ σημείο του προγράμματος που αποφασίζει ποια υποκλάση
 * του Ticket αντιστοιχεί σε κάθε κατηγορία αιτήματος.
 *
 * Οι clients (BookingOffice, PortKiosk, ...) ζητούν «ένα εισιτήριο για αυτό
 * το αίτημα» και παίρνουν ένα Ticket, χωρίς να γνωρίζουν τις υποκλάσεις.
 */
public class TicketFactory {

	public static Ticket createTicket(TicketRequest req, Sailing sailing) {
		switch (req.getCategory()) {
		case "DECK":
			return new DeckTicket(req.getPassenger(), sailing);
		case "SEAT":
			return new SeatTicket(req.getPassenger(), sailing);
		case "CABIN2":
			return new CabinTicket(req.getPassenger(), sailing, 2);
		case "CABIN4":
			return new CabinTicket(req.getPassenger(), sailing, 4);
		case "CAR":
			return new VehicleTicket(req.getPassenger(), sailing, req.getDetail());
		case "MOTO":   // Βήμα 1γ: η νέα κατηγορία προστίθεται ΜΟΝΟ εδώ (+ η νέα κλάση)
			return new MotoTicket(req.getPassenger(), sailing, req.getDetail());
		default:
			throw new IllegalArgumentException("Άγνωστη κατηγορία εισιτηρίου: " + req.getCategory());
		}
	}
}
