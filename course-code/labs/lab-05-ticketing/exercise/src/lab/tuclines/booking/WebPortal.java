package lab.tuclines.booking;

import lab.tuclines.model.Ticket;
import lab.tuclines.model.TicketRequest;

/** Το κανάλι πώλησης μέσω web (tuclines.gr). */
public class WebPortal {

	private final BookingOffice office = new BookingOffice();

	public void book(TicketRequest req) {
		try {
			Ticket t = office.book(req);
			System.out.println("[Web]        Εκδόθηκε: " + t);
		} catch (RuntimeException e) {
			System.out.println("[Web]        Αποτυχία: " + e.getMessage() + "  (" + req + ")");
		}
	}

	public void printReport() {
		office.printReport("Web");
	}
}
