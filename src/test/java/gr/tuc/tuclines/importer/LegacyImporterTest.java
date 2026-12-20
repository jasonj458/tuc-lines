package gr.tuc.tuclines.importer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.Customer;

/** Εισαγωγή των πραγματικών .DAT του mock server και των χαλασμένων εκδοχών τους. */
class LegacyImporterTest {

    static final Path LEGACY = Path.of("data/demo/legacy");

    /** Τα 9 πραγματικά αρχεία στη μνήμη, για να τα χαλάει κάθε test όπως θέλει. */
    static Map<String, String> realFiles() throws IOException {
        Map<String, String> files = new HashMap<>();
        for (String name : LegacyImporter.FILES) {
            files.put(name, Files.readString(LEGACY.resolve(name), StandardCharsets.UTF_8));
        }
        return files;
    }

    private final DAOFactory daos = new InMemoryDAOFactory();
    private final LegacyImporter importer = new LegacyImporter(daos);

    @Test
    void importsTheRealFilesWithTheirRelations() {
        ImportReport report = importer.importFolder(LEGACY);

        assertTrue(report.succeeded(), report.summary());
        assertEquals(5, report.imported().get("λιμάνια"));
        assertEquals(4, report.imported().get("πλοία"));
        assertEquals(16, report.imported().get("πρότυπα δρομολογίων"));
        assertEquals(3, report.imported().get("πρακτορεία"));
        assertEquals(150, report.imported().get("πελάτες"));

        // T101: γραμμή CHQ-PIR, κατεύθυνση AB, 21:00, 540 λεπτά, καθημερινά, πλοίο KYD.
        Route t101 = daos.getRouteDAO().findById("T101").orElseThrow();
        assertSame(daos.getPortDAO().findById("CHQ").orElseThrow(), t101.getDeparturePort());
        assertSame(daos.getPortDAO().findById("PIR").orElseThrow(), t101.getArrivalPort());
        assertSame(daos.getShipDAO().findById("KYD").orElseThrow(), t101.getDefaultShip());
        assertEquals(LocalTime.of(21, 0), t101.getDepartureTime());
        assertEquals(Duration.ofMinutes(540), t101.getDuration());
        assertEquals("MON,TUE,WED,THU,FRI,SAT,SUN", t101.getDaysOfWeek());
        assertEquals(LocalDate.of(2027, 6, 1), t101.getValidFrom());
        assertEquals(14, t101.getRouteTariffs().size());            // 7 κατηγορίες × 2 περίοδοι

        // T102: η ίδια γραμμή αντίστροφα (BA). T103: μάσκα 1010101.
        Route t102 = daos.getRouteDAO().findById("T102").orElseThrow();
        assertEquals("PIR", t102.getDeparturePort().getPortCode());
        assertEquals("CHQ", t102.getArrivalPort().getPortCode());
        assertEquals("MON,WED,FRI,SUN", daos.getRouteDAO().findById("T103").orElseThrow().getDaysOfWeek());

        // Το ταχύπλοο ARA δεν έχει κατάστρωμα (0 στο PLOIA.DAT) και η γραμμή του έχει 6 τιμές.
        Ship ara = daos.getShipDAO().findById("ARA").orElseThrow();
        assertTrue(ara.getSeatCapacities().stream().noneMatch(c -> c.getSeatCategory() == SeatCategory.DECK));
        assertEquals(6, daos.getRouteDAO().findById("T301").orElseThrow().getRouteTariffs().size());

        Agency aegh = daos.getAgencyDAO().findById("AEGH").orElseThrow();
        assertEquals(new BigDecimal("8.00"), aegh.getCommissionRate());
        assertEquals(new BigDecimal("10000.00"), aegh.getWallet().getCreditLimit());
        assertEquals("AEGH", aegh.getAgencyServiceCode());

        Customer first = (Customer) daos.getUserDAO().findById("P00001").orElseThrow();
        assertEquals("ΜΙΧΑΛΗΣ ΜΑΝΩΛΑΚΗΣ", first.getFullName());
        assertEquals("P00001", first.getPassword());
        assertNull(((Customer) daos.getUserDAO().findById("P00037").orElseThrow()).getPhone());
    }

    @Test
    void reportsTheInconsistenciesOfTheRealFilesAsWarnings() {
        ImportReport report = importer.importFolder(LEGACY);

        assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("TIMES.DAT γραμμή 51: τέλος υπηρεσίας 0.00")));
        assertTrue(report.warnings().stream().anyMatch(w -> w.startsWith("LIMENES.DAT: δεν έχει τέλος λιμένα")));
        assertEquals(4, report.warnings().stream().filter(w -> w.contains("δεν έχει κινητό")).count());
    }

    @Test
    void badRowsAreReportedWithFileAndLineAndNothingIsSaved() throws IOException {
        Map<String, String> files = realFiles();
        files.put("PLOIA.DAT", files.get("PLOIA.DAT").replace("KYD;ΚΎΔΩΝ;ΜΕΓΑΛΟ Ε/Γ-Ο/Γ;800", "KYD;ΚΎΔΩΝ;ΜΕΓΑΛΟ Ε/Γ-Ο/Γ;8x0"));
        files.put("GRAMMES.DAT", files.get("GRAMMES.DAT").replace("HER-JTR;HER;JTR", "HER-JTR;HER;XXX"));
        files.put("PELATES.DAT", files.get("PELATES.DAT").replace("mihalis.manolakis@example.gr", "όχι-email"));

        ImportReport report = importer.importFrom(files::get);

        assertFalse(report.succeeded());
        assertTrue(report.errors().contains("PLOIA.DAT γραμμή 3: KATASTROMA: Άκυρος ακέραιος TUCRES: '8x0'"),
                report.summary());
        assertTrue(report.errors().contains("GRAMMES.DAT γραμμή 5: άγνωστος κωδικός XXX στο LIMANI_B"));
        assertTrue(report.errors().contains("PELATES.DAT γραμμή 3: άκυρο EMAIL 'όχι-email'"));
        // Εξαρτώμενα σφάλματα: χωρίς το KYD δεν γίνεται η γραμμή CHQ-PIR, χωρίς αυτή ούτε το T101.
        assertTrue(report.errors().contains("GRAMMES.DAT γραμμή 3: άγνωστος κωδικός KYD στο SYNITHES_PLOIO"));
        assertTrue(report.errors().contains("PROGRAMMA.DAT γραμμή 3: άγνωστος κωδικός CHQ-PIR στο GRAMMI"));
        assertTrue(report.errors().contains("PROGRAMMA.DAT γραμμή 15: άγνωστος κωδικός HER-JTR στο GRAMMI"));
        assertNothingSaved(report);
    }

    @Test
    void wrongStructureStopsTheImport() throws IOException {
        Map<String, String> files = realFiles();
        files.put("LIMENES.DAT", files.get("LIMENES.DAT").replace("ROWS=5", "ROWS=6"));
        files.put("PRAKTOREIA.DAT", files.get("PRAKTOREIA.DAT").replace("#EOF", ""));
        files.put("EPOXES.DAT", files.get("EPOXES.DAT").replace("EPOXI;APO_HHMM", "EPOXH;APO_HHMM"));
        files.put("TIMES.DAT", files.get("TIMES.DAT").replace("HER-PIR;ΥΨΗΛΗ;ΘΕΣΗ;55,00", "HER-PIR;ΥΨΗΛΗ;55,00"));

        ImportReport report = importer.importFrom(files::get);

        assertTrue(report.errors().contains("LIMENES.DAT: η κεφαλίδα γράφει ROWS=6 αλλά υπάρχουν 5 γραμμές"));
        assertTrue(report.errors().contains("PRAKTOREIA.DAT: λείπει η γραμμή #EOF (το αρχείο είναι κομμένο)"));
        assertTrue(report.errors().contains("EPOXES.DAT γραμμή 2: οι στήλες πρέπει να είναι EPOXI;APO_HHMM;EOS_HHMM"));
        assertTrue(report.errors().contains("TIMES.DAT γραμμή 19: 3 πεδία αντί για 4"));
        assertNothingSaved(report);
    }

    @Test
    void missingFileIsAnError() throws IOException {
        Map<String, String> files = realFiles();
        files.remove("PELATES.DAT");

        ImportReport report = importer.importFrom(name -> {
            String text = files.get(name);
            if (text == null) {
                throw new IllegalStateException("404");
            }
            return text;
        });

        assertEquals(List.of("PELATES.DAT: δεν διαβάζεται (404)"), report.errors());
        assertNothingSaved(report);
    }

    @Test
    void seatListThatDisagreesWithTheShipIsAWarning() throws IOException {
        Map<String, String> files = realFiles();
        // Μία καμπίνα λιγότερη για το KYD στο THESEIS.DAT (και ROWS 1269).
        String seats = files.get("THESEIS.DAT").replace("ROWS=1270", "ROWS=1269");
        int line = seats.indexOf("KYD;ΚΑΜΠΙΝΑ2;");
        seats = seats.substring(0, line) + seats.substring(seats.indexOf("\r\n", line) + 2);
        files.put("THESEIS.DAT", seats);

        ImportReport report = importer.importFrom(files::get);

        assertTrue(report.succeeded(), report.summary());
        assertTrue(report.warnings().contains(
                "THESEIS.DAT: το πλοίο KYD έχει 10 ΚΑΜΠΙΝΑ2 στο PLOIA.DAT αλλά 9 αριθμημένες"));
    }

    private void assertNothingSaved(ImportReport report) {
        assertTrue(report.imported().isEmpty());
        assertTrue(daos.getPortDAO().findAll().isEmpty());
        assertTrue(daos.getShipDAO().findAll().isEmpty());
        assertTrue(daos.getRouteDAO().findAll().isEmpty());
        assertTrue(daos.getAgencyDAO().findAll().isEmpty());
        assertTrue(daos.getUserDAO().findAll().isEmpty());
    }

    @Test
    void bothSeasonsAreRequired() throws IOException {
        Map<String, String> files = realFiles();
        files.put("EPOXES.DAT", files.get("EPOXES.DAT").replace("ROWS=2", "ROWS=1").replace("ΧΑΜΗΛΗ;01/10;31/05\r\n", ""));

        ImportReport report = importer.importFrom(files::get);

        assertTrue(report.errors().contains("EPOXES.DAT: λείπει η περίοδος ΧΑΜΗΛΗ"), report.summary());
        assertNothingSaved(report);
    }

    @Test
    void routesOfAShipOutOfServiceAreInactive() throws IOException {
        Map<String, String> files = realFiles();
        files.put("PLOIA.DAT", files.get("PLOIA.DAT").replace("70;30;10;Ν", "70;30;10;Ο"));   // ITA εκτός υπηρεσίας

        ImportReport report = importer.importFrom(files::get);

        assertTrue(report.succeeded(), report.summary());
        assertFalse(daos.getRouteDAO().findById("T401").orElseThrow().getIsActive());
        assertFalse(daos.getRouteDAO().findById("T402").orElseThrow().getIsActive());
        assertTrue(daos.getRouteDAO().findById("T101").orElseThrow().getIsActive());
    }
}
