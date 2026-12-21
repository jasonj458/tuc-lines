package gr.tuc.tuclines.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Consumer;

import gr.tuc.tuclines.interfaces.BookingDAO;
import gr.tuc.tuclines.interfaces.IntegrationException;
import gr.tuc.tuclines.interfaces.SalesEvent;
import gr.tuc.tuclines.interfaces.SalesEventSender;
import gr.tuc.tuclines.interfaces.SalesEventsReport;
import gr.tuc.tuclines.interfaces.SalesItem;
import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.booking.BookingStatus;
import gr.tuc.tuclines.model.booking.PassengerTicket;
import gr.tuc.tuclines.model.booking.Ticket;
import gr.tuc.tuclines.model.booking.TicketStatus;
import gr.tuc.tuclines.model.booking.VehicleTicket;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.simulation.SystemClock;

/**
 * Δηλώνει στο Agency Service τις πωλήσεις και ακυρώσεις εκτός πρακτορείων (ιστότοπος, εκδοτήριο),
 * ώστε τα πρακτορεία να βλέπουν σωστή διαθεσιμότητα (mock services §3.4).
 *
 * <p>Πώς δουλεύει: σε κάθε {@link #report()} συγκρίνει, για κάθε κράτηση πελάτη, τις μονάδες που
 * κρατά τώρα με αυτές που έχει ήδη δηλώσει. Αν αυξήθηκαν φτιάχνει γεγονός SOLD, αν μειώθηκαν
 * (ακύρωση, λήξη) γεγονός CANCELLED. Έτσι δεν χρειάζεται να αλλάξει καμία υπηρεσία κρατήσεων.
 * Κρατήσεις πρακτορείων δεν δηλώνονται (το πρακτορείο τις μαθαίνει από τα αποτελέσματα).</p>
 *
 * <p>Αν η αποστολή αποτύχει, τα γεγονότα μένουν στο outbox και ξαναστέλνονται με την ίδια σειρά
 * και τα ίδια eventId: ο server αγνοεί τα διπλά.</p>
 */
public class SalesEventReporter {

    private final BookingDAO bookings;
    private final SalesEventSender sender;
    private final SalesEvent.Channel channel;
    private final Consumer<State> saveState;

    public record State(Map<String, Map<String, Integer>> reported, List<SalesEvent> outbox, int nextEvent) {
        public State {
            Map<String, Map<String, Integer>> copy = new HashMap<>();
            reported.forEach((code, units) -> copy.put(code, Map.copyOf(units)));
            reported = Map.copyOf(copy);
            outbox = List.copyOf(outbox);
            if (nextEvent < 1) {
                throw new IllegalArgumentException("Invalid next sales event number");
            }
        }
    }

    /** Τι έχουμε ήδη δηλώσει ανά κράτηση: κατηγορία → ποσότητα. */
    private final Map<String, Map<String, Integer>> reported = new HashMap<>();
    private final List<SalesEvent> outbox = new ArrayList<>();
    private int nextEvent = 1;

    public SalesEventReporter(BookingDAO bookings, SalesEventSender sender, SalesEvent.Channel channel) {
        this(bookings, sender, channel, null, ignored -> { });
    }

    public SalesEventReporter(BookingDAO bookings, SalesEventSender sender, SalesEvent.Channel channel,
            State restored, Consumer<State> saveState) {
        this.bookings = Objects.requireNonNull(bookings, "bookings");
        this.sender = Objects.requireNonNull(sender, "sender");
        this.channel = Objects.requireNonNull(channel, "channel");
        this.saveState = Objects.requireNonNull(saveState, "saveState");
        if (restored != null) {
            reported.putAll(restored.reported());
            outbox.addAll(restored.outbox());
            nextEvent = restored.nextEvent();
        }
    }

    private void checkpoint() {
        saveState.accept(new State(reported, outbox, nextEvent));
    }

    /** Νέα εκτέλεση προσομοίωσης (ο server ξεκινά από την αρχή): ξαναρχίζει και η δήλωση. */
    public synchronized void reset() {
        reported.clear();
        outbox.clear();
        nextEvent = 1;
        checkpoint();
    }

    /** Γεγονότα που περιμένουν αποστολή. */
    public synchronized int pending() {
        return outbox.size();
    }

    /**
     * Φτιάχνει τα γεγονότα που λείπουν και τα στέλνει.
     *
     * @return μηνύματα για το ημερολόγιο της προσομοίωσης (άδειο αν δεν έγινε τίποτα)
     */
    public synchronized List<String> report() {
        List<String> log = new ArrayList<>();
        for (Booking booking : bookings.findAll()) {
            if (booking.getAgency() == null) {
                collect(booking);
            }
        }
        if (outbox.isEmpty()) {
            return log;
        }
        // Με χαμένη απάντηση ο επόμενος κύκλος θα στείλει τα ίδια αναγνωριστικά.
        checkpoint();
        try {
            SalesEventsReport report = sender.postSalesEvents(List.copyOf(outbox));
            log.add("Δηλώθηκαν " + report.stored() + " γεγονότα πωλήσεων");
            if (!report.unknownSailing().isEmpty()) {
                // Μόνιμο λάθος: το δρομολόγιο δεν υπάρχει στον server, η επανάληψη δεν βοηθά.
                log.add("Δηλώσεις για άγνωστο δρομολόγιο: " + report.unknownSailing());
                outbox.removeIf(event -> report.unknownSailing().contains(event.eventId()));
            }
            var accepted = new SalesEventsReport(report.stored(), report.duplicates(), List.of());
            if (accepted.isComplete(outbox.stream().map(SalesEvent::eventId).toList())) {
                outbox.clear();
            } else {
                log.add("Μερική αποδοχή δηλώσεων πωλήσεων (" + report.stored() + "/" + outbox.size() + ").");
            }
            checkpoint();
        } catch (IntegrationException failure) {
            log.add("Αποτυχία δήλωσης πωλήσεων (" + outbox.size() + " σε αναμονή): " + failure.getMessage());
        }
        return log;
    }

    private void collect(Booking booking) {
        Map<String, Integer> now = unitsOf(booking);
        Map<String, Integer> before = reported.getOrDefault(booking.getBookingCode(), Map.of());
        List<SalesItem> sold = new ArrayList<>();
        List<SalesItem> cancelled = new ArrayList<>();
        Map<String, Integer> all = new TreeMap<>(before);
        now.forEach((category, quantity) -> all.merge(category, 0, Integer::sum));
        all.keySet().forEach(category -> {
            int diff = now.getOrDefault(category, 0) - before.getOrDefault(category, 0);
            if (diff > 0) {
                sold.add(new SalesItem(category, diff));
            } else if (diff < 0) {
                cancelled.add(new SalesItem(category, -diff));
            }
        });
        String sailingId = booking.getTrip().getTripCode();       // ο κωδικός δρομολογίου είναι το sailingId
        if (!sold.isEmpty()) {
            outbox.add(newEvent("SOLD", sailingId, sold));
        }
        if (!cancelled.isEmpty()) {
            outbox.add(newEvent("CANCELLED", sailingId, cancelled));
        }
        reported.put(booking.getBookingCode(), now);
    }

    private SalesEvent newEvent(String type, String sailingId, List<SalesItem> items) {
        return new SalesEvent(String.format("SE%07d", nextEvent++), SystemClock.getInstance().now(), type,
                sailingId, channel, items);
    }

    /**
     * Οι μονάδες που κρατά η κράτηση: τίποτα αν έληξε ή ακυρώθηκε, αλλιώς ένα ανά εισιτήριο που
     * δεν ακυρώθηκε. Στις κατηγορίες του Agency Service (SEAT, CABIN_2, CAR, MOTO…).
     */
    private static Map<String, Integer> unitsOf(Booking booking) {
        Map<String, Integer> units = new HashMap<>();
        if (booking.getStatus() == BookingStatus.EXPIRED || booking.getStatus() == BookingStatus.CANCELLED) {
            return units;
        }
        java.util.Set<String> countedCabins = new java.util.HashSet<>();
        for (Ticket ticket : booking.getTickets()) {
            if (ticket.getStatus() == TicketStatus.CANCELLED) {
                continue;
            }
            if (ticket instanceof VehicleTicket vehicle) {
                units.merge(vehicleName(vehicle), 1, Integer::sum);
                continue;
            }
            PassengerTicket passenger = (PassengerTicket) ticket;
            if (passenger.getPassengerCategory() == gr.tuc.tuclines.model.booking.PassengerCategory.INFANT) {
                continue;
            }
            String cabinTag = passenger.getSeatNumber();
            if (cabinTag != null && cabinTag.startsWith("CABIN_") && !countedCabins.add(cabinTag)) {
                continue;
            }
            units.merge(seatName(passenger.getSeatCategory()), 1, Integer::sum);
        }
        return units;
    }

    private static String seatName(SeatCategory category) {
        return switch (category) {
            case NUMBERED_SEAT -> "SEAT";
            case CABIN_2_BED -> "CABIN_2";
            case CABIN_4_BED -> "CABIN_4";
            default -> category.name();
        };
    }

    private static String vehicleName(VehicleTicket ticket) {
        return switch (ticket.getVehicleCategory()) {
            case MOTORCYCLE -> "MOTO";
            default -> ticket.getVehicleCategory().name();
        };
    }
}
