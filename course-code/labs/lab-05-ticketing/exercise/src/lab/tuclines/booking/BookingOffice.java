package lab.tuclines.booking;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lab.tuclines.model.CabinTicket;
import lab.tuclines.model.DeckTicket;
import lab.tuclines.model.Sailing;
import lab.tuclines.model.SeatTicket;
import lab.tuclines.model.Ticket;
import lab.tuclines.model.TicketRequest;
import lab.tuclines.model.VehicleTicket;

/**
 * Το γραφείο κρατήσεων της TUC Lines: γνωρίζει τα δρομολόγια της ημέρας,
 * εκδίδει εισιτήρια και κρατά το αρχείο των εισιτηρίων που εξέδωσε.
 */
public class BookingOffice {

	private final Map<String, Sailing> sailings = new LinkedHashMap<String, Sailing>();
	private final List<Ticket> issued = new ArrayList<Ticket>();
	private int nextNumber = 1;

	public BookingOffice() {
		loadTimetable();
	}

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
		Ticket ticket = createTicket(req, sailing);
		sailing.sellPlace();
		ticket.setNumber(nextNumber++);
		issued.add(ticket);
		return ticket;
	}

	/** Δημιουργεί το κατάλληλο είδος εισιτηρίου ανάλογα με την κατηγορία του αιτήματος. */
	private Ticket createTicket(TicketRequest req, Sailing sailing) {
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
		default:
			throw new IllegalArgumentException("Άγνωστη κατηγορία εισιτηρίου: " + req.getCategory());
		}
	}

	public List<Ticket> getIssuedTickets() {
		return Collections.unmodifiableList(issued);
	}

	public Collection<Sailing> getSailings() {
		return Collections.unmodifiableCollection(sailings.values());
	}

	/** Τυπώνει τα εισιτήρια που εξέδωσε αυτό το γραφείο και τις θέσεις που βλέπει. */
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
