package lab.tuclines.reports;

import java.util.LinkedHashMap;
import java.util.Map;

import lab.tuclines.booking.BookingOffice;
import lab.tuclines.model.Sailing;
import lab.tuclines.model.Ticket;

/**
 * Βήμα 2β: η αναφορά ημέρας για τη Διοίκηση. Βρίσκει ΜΟΝΗ της το γραφείο
 * κρατήσεων μέσω BookingOffice.getInstance() — κανείς δεν της το «περνάει».
 */
public class DailyReport {

	public static void print() {
		BookingOffice office = BookingOffice.getInstance();   // ενιαία πρόσβαση στο μοναδικό γραφείο

		System.out.println();
		System.out.println("=== Αναφορά ημέρας TUC Lines ===");

		// έσοδα ανά κατηγορία εισιτηρίου
		Map<String, Double> revenue = new LinkedHashMap<String, Double>();
		for (Ticket t : office.getIssuedTickets()) {
			Double sum = revenue.get(t.category());
			revenue.put(t.category(), (sum == null ? 0.0 : sum) + t.price());
		}
		for (Map.Entry<String, Double> e : revenue.entrySet()) {
			System.out.printf("%-8s %8.2f €%n", e.getKey(), e.getValue());
		}

		// πληρότητα ανά δρομολόγιο
		for (Sailing s : office.getSailings()) {
			int pct = (int) Math.round(100.0 * s.getSold() / s.getPlaces());
			System.out.printf("%-22s %-10s %d/%d θέσεις (%d%%)%n",
					s.getRoute(), s.getShip(), s.getSold(), s.getPlaces(), pct);
		}
	}
}
