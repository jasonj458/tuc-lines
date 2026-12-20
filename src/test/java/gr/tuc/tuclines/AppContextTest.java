package gr.tuc.tuclines;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PassengerRequest;
import gr.tuc.tuclines.model.booking.PassengerCategory;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.simulation.SystemClock;

/** Η εφαρμογή στήνεται από τα .DAT του demo, χωρίς mock server, και δουλεύει από άκρη σε άκρη. */
class AppContextTest {

    private static final Path LEGACY = Path.of("data/demo/legacy");

    @TempDir
    Path storage;

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void firstStartImportsTheLegacyDataAndCreatesTheDemoSailings() {
        AppContext app = AppContext.create(storage, LEGACY, null);

        assertTrue(app.search.findTripCodes("CHQ", "PIR", LocalDate.of(2027, 7, 6)).contains("T101-20270706"));
        assertEquals(3, app.daos.getAgencyDAO().findAll().size());
        assertNull(app.simulation);                                     // χωρίς κλειδί δεν υπάρχει προσομοίωση
        assertTrue(Files.exists(storage.resolve("ports.json")));        // τα δεδομένα γράφτηκαν σε JSON
    }

    @Test
    void aSecondStartReadsTheSavedDataWithoutDuplicates() {
        int trips = AppContext.create(storage, LEGACY, null).daos.getTripDAO().findAll().size();

        AppContext again = AppContext.create(storage, Path.of("does-not-exist"), null);   // δεν ξαναδιαβάζει .DAT

        assertEquals(trips, again.daos.getTripDAO().findAll().size());
    }

    @Test
    void aLoggedInCustomerCanBookAndSeeTheBooking() throws Exception {
        AppContext app = AppContext.create(storage, LEGACY, null);
        SystemClock.getInstance().setTime(LocalDate.of(2027, 7, 1).atTime(10, 0));

        app.setCurrentUser(app.accounts.login("P00001", "P00001").username());
        app.bookings.createBooking(new BookingRequest("T101-20270706", "T101", LocalDate.of(2027, 7, 6), "P00001",
                List.of(new PassengerRequest("Πελάτης Ένα", LocalDate.of(1990, 1, 1), PassengerCategory.ADULT,
                        SeatCategory.DECK, null, null)), List.of(), null));

        assertEquals(1, app.bookingQueries.myBookings().size());
    }
}
