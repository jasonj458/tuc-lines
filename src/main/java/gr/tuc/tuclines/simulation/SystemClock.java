package gr.tuc.tuclines.simulation;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Κοινό ρολόι της εφαρμογής (μοτίβο Singleton, Εργ. 5 και Εργ. 10).
 *
 * Πρόβλημα που λύνει: GUI, λήξεις κρατήσεων, check-in και προσομοίωση πρέπει
 * να βλέπουν το ίδιο «τώρα». Αν ο καθένας καλούσε LocalDateTime.now(), η
 * προσομοίωση δεν θα μπορούσε να μετακινήσει τον χρόνο για όλους μαζί.
 *
 * Δύο λειτουργίες:
 * - πραγματικός χρόνος (προεπιλογή): now() επιστρέφει την ώρα του υπολογιστή,
 * - προσομοιωμένος χρόνος: μετά από setTime(...), now() επιστρέφει τον
 *   χρόνο της προσομοίωσης, που προχωρά μόνο με advanceHours(...).
 *
 * Κανόνας: κανείς δεν καλεί LocalDateTime.now() απευθείας,
 * μόνο SystemClock.getInstance().now().
 */
public final class SystemClock {

    // Eager Singleton: το μοναδικό στιγμιότυπο φτιάχνεται μία φορά, όταν φορτωθεί η κλάση.
    private static final SystemClock INSTANCE = new SystemClock();

    // null σημαίνει πραγματικός χρόνος· αλλιώς ο τρέχων προσομοιωμένος χρόνος.
    private LocalDateTime simulatedTime;

    // Ιδιωτικός κατασκευαστής: κανείς εκτός κλάσης δεν κάνει new SystemClock().
    private SystemClock() {
    }

    /** Επιστρέφει το μοναδικό ρολόι της εφαρμογής. */
    public static SystemClock getInstance() {
        return INSTANCE;
    }

    // Οι μέθοδοι είναι synchronized γιατί το ρολόι το διαβάζουν
    // ταυτόχρονα το GUI (EDT) και το thread της προσομοίωσης.

    /** Το «τώρα» της εφαρμογής: πραγματικό ή προσομοιωμένο. */
    public synchronized LocalDateTime now() {
        if (simulatedTime == null) {
            return LocalDateTime.now();
        }
        return simulatedTime;
    }

    /** Περνά σε προσομοιωμένο χρόνο, ξεκινώντας από τη δοσμένη στιγμή (π.χ. D+0 του σεναρίου). */
    public synchronized void setTime(LocalDateTime time) {
        if (time == null) {
            throw new IllegalArgumentException("time is required");
        }
        simulatedTime = time;
    }

    /** Ωριαίο βήμα της προσομοίωσης. Επιτρέπεται μόνο σε προσομοιωμένο χρόνο. */
    public synchronized void advanceHours(int hours) {
        if (simulatedTime == null) {
            throw new IllegalStateException("advanceHours needs simulated time; call setTime first");
        }
        if (hours < 0) {
            throw new IllegalArgumentException("hours must not be negative");
        }
        simulatedTime = simulatedTime.plusHours(hours);
    }

    /** Επιστροφή σε πραγματικό χρόνο (π.χ. στο τέλος της προσομοίωσης). */
    public synchronized void useRealTime() {
        simulatedTime = null;
    }

    /**
     * Το ίδιο ρολόι ως java.time.Clock, για τα services που δέχονται Clock στον constructor
     * (π.χ. StubBookingService). Έτσι διαβάζουν και αυτά τον προσομοιωμένο χρόνο.
     */
    public Clock asClock() {
        final ZoneId zone = ZoneId.systemDefault();
        return new Clock() {
            @Override
            public ZoneId getZone() {
                return zone;
            }

            @Override
            public Clock withZone(ZoneId newZone) {
                throw new UnsupportedOperationException("the zone of SystemClock is fixed");
            }

            @Override
            public Instant instant() {
                return now().atZone(zone).toInstant();
            }
        };
    }

    /** true όταν το ρολόι δείχνει προσομοιωμένο χρόνο. */
    public synchronized boolean isSimulated() {
        return simulatedTime != null;
    }
}
