package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.OperationsAssociations;
import gr.tuc.tuclines.util.Require;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class Trip {

    private final String tripCode;
    private final LocalDateTime originalDepartureDateTime;
    private LocalDateTime departureDateTime;
    private LocalDateTime arrivalDateTime;
    private LocalDateTime actualDepartureTime;
    private LocalDateTime actualArrivalTime;
    private String cancellationReason;
    private TripStatus status;
    private final Route route;
    private Ship ship;
    private final List<Notification> notifications = new ArrayList<>();

    /**
     * Package-private: τα δρομολόγια δημιουργούνται μόνο μέσω {@link Route#scheduleTrip},
     * ώστε η Route να ελέγχει τη μοναδικότητα του κωδικού πριν καταχωρίσει το Trip.
     * Ένα νέο δρομολόγιο ξεκινά {@link TripStatus#SCHEDULED}, με την αρχική ώρα αναχώρησης
     * ίση με την προγραμματισμένη.
     */
    Trip(String tripCode, LocalDateTime departureDateTime, LocalDateTime arrivalDateTime, Route route, Ship ship) {
        requireArrivalAfterDeparture(departureDateTime, arrivalDateTime);
        this.tripCode = Require.text(tripCode, "tripCode");
        this.originalDepartureDateTime = departureDateTime;
        this.departureDateTime = departureDateTime;
        this.arrivalDateTime = arrivalDateTime;
        this.status = TripStatus.SCHEDULED;
        this.route = Objects.requireNonNull(route, "route");
        this.ship = Objects.requireNonNull(ship, "ship");
    }

    public String getTripCode() {
        return tripCode;
    }

    public LocalDateTime getOriginalDepartureDateTime() {
        return originalDepartureDateTime;
    }

    public LocalDateTime getDepartureDateTime() {
        return departureDateTime;
    }

    /** @throws IllegalArgumentException αν η νέα αναχώρηση δεν είναι πριν την {@link #getArrivalDateTime()} */
    public void setDepartureDateTime(LocalDateTime departureDateTime) {
        reschedule(departureDateTime, arrivalDateTime);
    }

    public LocalDateTime getArrivalDateTime() {
        return arrivalDateTime;
    }

    /** @throws IllegalArgumentException αν η νέα άφιξη δεν είναι μετά την {@link #getDepartureDateTime()} */
    public void setArrivalDateTime(LocalDateTime arrivalDateTime) {
        reschedule(departureDateTime, arrivalDateTime);
    }

    /**
     * Αλλάζει μαζί αναχώρηση και άφιξη (π.χ. καθυστέρηση που μεταθέτει και τις δύο),
     * χωρίς ενδιάμεση άκυρη κατάσταση. Η {@link #getOriginalDepartureDateTime()} δεν αλλάζει.
     *
     * @throws IllegalArgumentException αν η άφιξη δεν είναι μετά την αναχώρηση
     */
    public void reschedule(LocalDateTime departureDateTime, LocalDateTime arrivalDateTime) {
        requireArrivalAfterDeparture(departureDateTime, arrivalDateTime);
        this.departureDateTime = departureDateTime;
        this.arrivalDateTime = arrivalDateTime;
    }

    public LocalDateTime getActualDepartureTime() {
        return actualDepartureTime;
    }

    public void setActualDepartureTime(LocalDateTime actualDepartureTime) {
        this.actualDepartureTime = actualDepartureTime;
    }

    public LocalDateTime getActualArrivalTime() {
        return actualArrivalTime;
    }

    public void setActualArrivalTime(LocalDateTime actualArrivalTime) {
        this.actualArrivalTime = actualArrivalTime;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public void setCancellationReason(String cancellationReason) {
        this.cancellationReason = cancellationReason;
    }

    public TripStatus getStatus() {
        return status;
    }

    public void setStatus(TripStatus status) {
        this.status = Require.present(status, "status");
    }

    public Route getRoute() {
        return route;
    }

    public Ship getShip() {
        return ship;
    }

    /**
     * Αλλάζει το πλοίο που εκτελεί το δρομολόγιο (ΛΑ 42, ΕΚ 19: ο διαχειριστής αλλάζει
     * το πλοίο ενός προγραμματισμένου δρομολογίου). Η πολλαπλότητα {@code 1} του
     * Σχ. 8.1 ({@code Trip "0..*" -- "1" Ship}) σημαίνει ότι το νέο πλοίο δεν μπορεί
     * να είναι {@code null}.
     * <p>
     * Το model δεν ελέγχει αν το νέο πλοίο χωράει τις υπάρχουσες κρατήσεις ή αν το
     * δρομολόγιο βρίσκεται σε κατάσταση που επιτρέπει αλλαγή: αυτοί οι έλεγχοι
     * ανήκουν στο service που υλοποιεί την περίπτωση χρήσης.
     *
     * @param newShip το νέο πλοίο, όχι {@code null}
     * @throws NullPointerException αν {@code newShip} είναι {@code null}
     */
    public void changeShip(Ship newShip) {
        this.ship = Objects.requireNonNull(newShip, "ship");
    }

    /**
     * Prototype: φτιάχνει από αυτό το δρομολόγιο (το πρότυπο) ένα νέο για άλλη ημερομηνία.
     *
     * Πρόβλημα που λύνει: μια γραμμή εκτελείται κάθε μέρα και κάθε δρομολόγιό της είναι ίδιο με
     * τα άλλα, εκτός από την ημερομηνία και τον κωδικό. Αντί να ξαναδίνουμε τα ίδια στοιχεία
     * με {@code new} κάθε φορά, αντιγράφουμε το πρότυπο και αλλάζουμε μόνο αυτά τα δύο.
     *
     * Το αντίγραφο:
     * - έχει κωδικό «κωδικός προτύπου-ΕΕΕΕΜΜΗΗ», π.χ. T101-20270706 (η μορφή του Agency Service),
     * - αναχωρεί την ίδια ώρα της ημέρας (με βάση την αρχική ώρα αναχώρησης του προτύπου) και
     *   διαρκεί όσο το πρότυπο, ακόμα κι αν το πρότυπο έχει καθυστερήσει,
     * - έχει την ίδια γραμμή και το ίδιο πλοίο,
     * - ξεκινά καθαρό: SCHEDULED, χωρίς πραγματικές ώρες, αιτία ακύρωσης ή ειδοποιήσεις.
     *
     * Το αντίγραφο καταχωρίζεται στη γραμμή (μέσω {@link Route#scheduleTrip}), που ελέγχει ότι ο
     * κωδικός είναι μοναδικός μέσα στη γραμμή. Η μοναδικότητα σε όλο το σύστημα ελέγχεται όταν
     * το αντίγραφο αποθηκεύεται με το TripDAO. Η διάρκεια του ταξιδιού είναι η τρέχουσα του
     * προτύπου (άφιξη μείον αναχώρηση), που δεν αλλάζει όταν το πρότυπο καθυστερεί.
     *
     * @param date η ημερομηνία του νέου δρομολογίου
     * @return το νέο δρομολόγιο
     * @throws IllegalArgumentException αν η γραμμή έχει ήδη δρομολόγιο με τον ίδιο κωδικό
     */
    public Trip copyFor(LocalDate date) {
        Objects.requireNonNull(date, "date");
        LocalDateTime departure = date.atTime(originalDepartureDateTime.toLocalTime());
        Duration crossing = Duration.between(departureDateTime, arrivalDateTime);
        String code = tripCode + "-" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
        return route.scheduleTrip(code, departure, departure.plus(crossing), ship);
    }

    public List<Notification> getNotifications() {
        synchronized (OperationsAssociations.LOCK) {
            return List.copyOf(notifications);
        }
    }

    /** Κρατά και τις δύο πλευρές της σχέσης Trip 0..1 -- 0..* Notification. */
    public void addNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            notification.setTrip(this);
        }
    }

    public void removeNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (notification.getTrip() == this) {
                notification.setTrip(null);
            } else {
                notifications.remove(notification);
            }
        }
    }

    /** Called by {@link Notification#setTrip(Trip)} to keep the back-reference in sync. */
    public void attachNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (!notifications.contains(notification)) {
                notifications.add(notification);
            }
        }
    }

    /** Called by {@link Notification#setTrip(Trip)} when the link moves elsewhere. */
    public void forgetNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            notifications.remove(notification);
        }
    }

    /**
     * Δύο δρομολόγια είναι ίσα όταν έχουν τον ίδιο {@code tripCode}, ανεξάρτητα από τη γραμμή,
     * επειδή ο κωδικός είναι μοναδικός σε όλο το σύστημα (τον επιβάλλει το {@code TripDAO.save}).
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Trip trip = (Trip) o;
        return tripCode.equals(trip.tripCode);
    }

    @Override
    public int hashCode() {
        return tripCode.hashCode();
    }

    /**
     * Δρομολόγιο: η άφιξη είναι αυστηρά μετά την αναχώρηση. Package-private, ώστε να τον
     * χρησιμοποιεί και η {@link Route#scheduleTrip} πριν δημιουργήσει το Trip.
     */
    static void requireArrivalAfterDeparture(LocalDateTime departure, LocalDateTime arrival) {
        Require.present(departure, "departureDateTime");
        Require.present(arrival, "arrivalDateTime");
        if (!arrival.isAfter(departure)) {
            throw new IllegalArgumentException("arrivalDateTime " + arrival
                    + " must be after departureDateTime " + departure);
        }
    }
}
