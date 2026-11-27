package lab.tuclines.booking;

import lab.tuclines.model.TicketRequest;

/**
 * Μια «ημέρα» πωλήσεων της TUC Lines: αιτήματα φτάνουν από το web και από το
 * εκδοτήριο του λιμανιού, και στο τέλος τυπώνονται οι αναφορές.
 *
 * Αίτημα αλλαγής της Εμπορικής Διεύθυνσης: να πωλούνται και εισιτήρια
 * μοτοσυκλέτας (κατηγορία MOTO, τιμή 0,75 x κατάστρωμα, με πινακίδα).
 */
public class TicketingApp {

	public static void main(String[] args) {
		WebPortal web = new WebPortal();
		PortKiosk kiosk = new PortKiosk();

		// Χανιά – Πειραιάς: 3 θέσεις προς πώληση απόψε
		web.book(new TicketRequest("DECK", "CHQ-PIR", "Κατερίνα Βασιλάκη"));
		web.book(new TicketRequest("CABIN4", "CHQ-PIR", "Οικογένεια Βασιλάκη"));
		kiosk.quote(new TicketRequest("CAR", "CHQ-PIR", "Γιάννης Μαρκάκης", "ΧΝΑ-1234"));
		kiosk.book(new TicketRequest("CAR", "CHQ-PIR", "Γιάννης Μαρκάκης", "ΧΝΑ-1234"));
		kiosk.book(new TicketRequest("SEAT", "CHQ-PIR", "Ελένη Παπαδάκη"));
		web.book(new TicketRequest("SEAT", "CHQ-PIR", "Μανώλης Σηφάκης"));

		// Πειραιάς – Μήλος: το νέο αίτημα της Εμπορικής Διεύθυνσης
		web.book(new TicketRequest("MOTO", "PIR-MLO", "Νίκος Καλογεράκης", "ΑΒΧ-12"));
		kiosk.quote(new TicketRequest("MOTO", "PIR-MLO", "Νίκος Καλογεράκης", "ΑΒΧ-12"));

		// Ηράκλειο – Πειραιάς
		web.book(new TicketRequest("DECK", "HER-PIR", "Μαρία Σταυρουλάκη"));

		web.printReport();
		kiosk.printReport();
	}
}
