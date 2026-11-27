package lab.tuclines.booking;

import lab.tuclines.model.Sailing;
import lab.tuclines.model.Ticket;
import lab.tuclines.model.TicketFactory;
import lab.tuclines.model.TicketRequest;

/**
 * Το εκδοτήριο του λιμανιού. Εκτός από έκδοση, δίνει και προσφορά τιμής
 * (quote) πριν ο επιβάτης αποφασίσει.
 */
public class PortKiosk {

	// Βήμα 2α: όχι new — το ένα και μοναδικό γραφείο
	private final BookingOffice office = BookingOffice.getInstance();

	/** Υπολογίζει και τυπώνει την τιμή, χωρίς να εκδώσει εισιτήριο. */
	public void quote(TicketRequest req) {
		Sailing sailing = office.findSailing(req.getSailingCode());
		try {
			Ticket t = TicketFactory.createTicket(req, sailing);   // Βήμα 1β: το ίδιο σημείο απόφασης
			System.out.printf("[Εκδοτήριο]  Προσφορά: %s, %s -> %.2f €%n", t.category(), sailing, t.price());
		} catch (IllegalArgumentException e) {
			System.out.println("[Εκδοτήριο]  " + e.getMessage());
		}
	}

	public void book(TicketRequest req) {
		try {
			Ticket t = office.book(req);
			System.out.println("[Εκδοτήριο]  Εκδόθηκε: " + t);
		} catch (RuntimeException e) {
			System.out.println("[Εκδοτήριο]  Αποτυχία: " + e.getMessage() + "  (" + req + ")");
		}
	}
}
