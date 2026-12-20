package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.importer.LegacyImporter;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

/** Δρομολόγια από τα πρότυπα του PROGRAMMA.DAT, όπως τα δίνει και το getTimetable του mock server. */
class TimetableGeneratorTest {

    private final InMemoryDAOFactory daos = new InMemoryDAOFactory();
    private TimetableGenerator generator;

    @BeforeEach
    void importLegacyData() {
        assertTrue(new LegacyImporter(daos).importFolder(Path.of("data/demo/legacy")).succeeded());
        generator = new TimetableGenerator(daos.getRouteDAO(), daos.getTripDAO());
    }

    @Test
    void sameSailingsAsTheMockServerTimetable() {
        // Το παράδειγμα του ReadMe: getTimetable("2027-07-05", "2027-07-09") δίνει count 34.
        assertEquals(34, generator.createTrips(LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 9)));

        Trip trip = daos.getTripDAO().findById("T101-20270706").orElseThrow();
        assertEquals("CHQ", trip.getRoute().getDeparturePort().getPortCode());
        assertEquals("PIR", trip.getRoute().getArrivalPort().getPortCode());
        assertEquals(LocalDateTime.of(2027, 7, 6, 21, 0), trip.getDepartureDateTime());
        assertEquals(LocalDateTime.of(2027, 7, 7, 6, 0), trip.getArrivalDateTime());
        assertEquals("KYD", trip.getShip().getShipId());
        assertEquals(TripStatus.SCHEDULED, trip.getStatus());
    }

    @Test
    void followsWeekdaysAndValidity() {
        // Τετάρτη 11/11/2026: ισχύουν μόνο τα T103/T104 (Δ-Τ-Π-Κ) από 1/11 και όχι τα T401/T402 (Τ-Π-Σ).
        assertEquals(2, generator.createTrips(LocalDate.of(2026, 11, 11), LocalDate.of(2026, 11, 11)));
        assertTrue(daos.getTripDAO().findById("T103-20261111").isPresent());
        assertTrue(daos.getTripDAO().findById("T104-20261111").isPresent());
        // Πριν την 1/11/2026 δεν ισχύει κανένα πρότυπο.
        assertEquals(0, generator.createTrips(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 31)));
    }

    @Test
    void runningAgainDoesNotDuplicateTrips() {
        int first = generator.createTrips(LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 9));
        int again = generator.createTrips(LocalDate.of(2027, 7, 7), LocalDate.of(2027, 7, 12));

        assertEquals(34, first);
        assertEquals(first + again, daos.getTripDAO().findAll().size());
        assertEquals(0, generator.createTrips(LocalDate.of(2027, 7, 5), LocalDate.of(2027, 7, 12)));
    }

    @Test
    void rollsBackRouteTripWhenTripDaoSaveFails() {
        gr.tuc.tuclines.interfaces.TripDAO failingTrips = new gr.tuc.tuclines.interfaces.TripDAO() {
            @Override
            public void save(String id, gr.tuc.tuclines.model.network.Trip entity) {
                throw new IllegalStateException("disk full");
            }

            @Override
            public java.util.Optional<gr.tuc.tuclines.model.network.Trip> findById(String id) {
                return java.util.Optional.empty();
            }

            @Override
            public List<gr.tuc.tuclines.model.network.Trip> findAll() {
                return List.of();
            }

            @Override
            public void delete(String id) {
            }

            @Override
            public List<gr.tuc.tuclines.model.network.Trip> findByRouteAndDate(
                    String routeCode, LocalDate date) {
                return List.of();
            }
        };
        var failingGenerator = new TimetableGenerator(daos.getRouteDAO(), failingTrips);
        assertThrows(IllegalStateException.class,
                () -> failingGenerator.createTrips(LocalDate.of(2027, 7, 6), LocalDate.of(2027, 7, 6)));
        assertTrue(daos.getRouteDAO().findById("T101").orElseThrow().getTrips().isEmpty());
    }
}
