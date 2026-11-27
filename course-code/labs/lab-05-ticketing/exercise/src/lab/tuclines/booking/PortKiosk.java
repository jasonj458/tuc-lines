package lab.tuclines.booking;

import lab.tuclines.model.CabinTicket;
import lab.tuclines.model.DeckTicket;
import lab.tuclines.model.Sailing;
import lab.tuclines.model.SeatTicket;
import lab.tuclines.model.Ticket;
import lab.tuclines.model.TicketRequest;
import lab.tuclines.model.VehicleTicket;

/**
 * Το εκδοτήριο του λιμανιού. Εκτός από έκδοση, δίνει και προσφορά τιμής
 * (quote) πριν ο επιβάτης αποφασίσει.
 */
public class PortKiosk {

	private final BookingOffice office = new BookingOffice();

	/** Υπολογίζει και τυπώνει την τιμή, χωρίς να εκδώσει εισιτήριο. */
	public void quote(TicketRequest req) {
		Sailing sailing = office.findSailing(req.getSailingCode());
		Ticket t;
		switch (req.getCategory()) {
		case "DECK":
			t = new DeckTicket(req.getPassenger(), sailing);
			break;
		case "SEAT":
			t = new SeatTicket(req.getPassenger(), sailing);
			break;
		case "CABIN2":
			t = new CabinTicket(req.getPassenger(), sailing, 2);
			break;
		case "CABIN4":
			t = new CabinTicket(req.getPassenger(), sailing, 4);
			break;
		case "CAR":
			t = new VehicleTicket(req.getPassenger(), sailing, req.getDetail());
			break;
		default:
			System.out.println("[Εκδοτήριο]  Άγνωστη κατηγορία εισιτηρίου: " + req.getCategory());
			return;
		}
		System.out.printf("[Εκδοτήριο]  Προσφορά: %s, %s -> %.2f €%n", t.category(), sailing, t.price());
	}

	public void book(TicketRequest req) {
		try {
			Ticket t = office.book(req);
			System.out.println("[Εκδοτήριο]  Εκδόθηκε: " + t);
		} catch (RuntimeException e) {
			System.out.println("[Εκδοτήριο]  Αποτυχία: " + e.getMessage() + "  (" + req + ")");
		}
	}

	public void printReport() {
		office.printReport("Εκδοτήριο λιμανιού");
	}
}
