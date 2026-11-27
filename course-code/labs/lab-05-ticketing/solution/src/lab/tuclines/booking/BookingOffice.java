package lab.tuclines.booking;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lab.tuclines.model.Sailing;
import lab.tuclines.model.Ticket;
import lab.tuclines.model.TicketFactory;
import lab.tuclines.model.TicketRequest;

/**
 * Το γραφείο κρατήσεων της TUC Lines: γνωρίζει τα δρομολόγια της ημέρας,
 * εκδίδει εισιτήρια και κρατά το αρχείο των εισιτηρίων που εξέδωσε.
 *
 * Βήμα 2 (Singleton): υπάρχει ΕΝΑ μόνο γραφείο στο πρόγραμμα. Κανείς δεν
 * μπορεί να κάνει new BookingOffice(): όλοι παίρνουν το ίδιο μέσω getInstance().
 */
public class BookingOffice {

	// ---- Singleton (Βήμα 2α) ----
	private static BookingOffice instance;          // το μοναδικό στιγμιότυπο (lazy)

	public static BookingOffice getInstance() {
		if (instance == null) {
			instance = new BookingOffice();
		}
		return instance;
	}

	private BookingOffice() {                       // ιδιωτικός κατασκευαστής
		loadTimetable();
	}
	// -----------------------------

	private final Map<String, Sailing> sailings = new LinkedHashMap<String, Sailing>();
	private final List<Ticket> issued = new ArrayList<Ticket>();
	private int nextNumber = 1;

	/** Τα αποψινά δρομολόγια (απλοποίηση: λίγες θέσεις, για να φαίνεται η πληρότητα). */
	private void loadTimetable() {
		addSailing(new Sailing("CHQ-PIR", "Χανιά – Πειραιάς", "Κύδων", 40.0, 3));
		addSailing(new Sailing("HER-PIR", "Ηράκλειο – Πειραιάς", "Ελύρος", 42.0, 2));
		addSailing(new Sailing("HER-JTR", "Ηράκλειο – Σαντορίνη", "Αράδαινα", 60.0, 6));
		addSailing(new Sailing("PIR-MLO", "Πειραιάς – Μήλος", "Ίτανος", 38.0, 4));
	}

	private void addSailing(Sailing s) {
		sailings.put(s.getCode(), s);
	}

	public Sailing findSailing(String code) {
		Sailing s = sailings.get(code);
		if (s == null) {
			throw new IllegalArgumentException("Άγνωστο δρομολόγιο: " + code);
		}
		return s;
	}

	/** Εκδίδει εισιτήριο για το αίτημα: δεσμεύει θέση, δίνει αριθμό, το αρχειοθετεί. */
	public Ticket book(TicketRequest req) {
		Sailing sailing = findSailing(req.getSailingCode());
		Ticket ticket = TicketFactory.createTicket(req, sailing);   // Βήμα 1α: η factory αποφασίζει
		sailing.sellPlace();
		ticket.setNumber(nextNumber++);
		issued.add(ticket);
		return ticket;
	}

	public List<Ticket> getIssuedTickets() {
		return Collections.unmodifiableList(issued);
	}

	public Collection<Sailing> getSailings() {
		return Collections.unmodifiableCollection(sailings.values());
	}

	/** Τυπώνει τα εισιτήρια που εξέδωσε το γραφείο και τις θέσεις ανά δρομολόγιο. */
	public void printReport(String title) {
		System.out.println();
		System.out.println("=== Αναφορά: " + title + " ===");
		double total = 0;
		for (Ticket t : issued) {
			System.out.println(t);
			total += t.price();
		}
		System.out.printf("Σύνολο: %d εισιτήρια, %.2f €%n", issued.size(), total);
		System.out.print("Πωλήσεις/θέσεις ανά δρομολόγιο:");
		for (Sailing s : sailings.values()) {
			System.out.print("  " + s.getCode() + " " + s.getSold() + "/" + s.getPlaces());
		}
		System.out.println();
	}
}
