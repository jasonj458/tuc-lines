package gr.tuc.tuclines.dao.json;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import gr.tuc.tuclines.importer.ImportReport;
import gr.tuc.tuclines.importer.LegacyImporter;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Route;
import gr.tuc.tuclines.model.network.RouteTariff;
import gr.tuc.tuclines.model.network.Season;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.Ship;
import gr.tuc.tuclines.model.network.ShipSeatCapacity;
import gr.tuc.tuclines.model.network.ShipVehicleCapacity;
import gr.tuc.tuclines.model.network.TariffCategoryType;
import gr.tuc.tuclines.model.network.VehicleCategory;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethod;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.model.users.User;
import gr.tuc.tuclines.service.TimetableGenerator;

/** Αποθήκευση σε JSON και ανάκτηση με τα ίδια αναγνωριστικά και τις ίδιες σχέσεις. */
class JsonDAOFactoryTest {

    @TempDir
    Path folder;

    @Test
    void importedDataIsReloadedWithSameIdsAndRelations() {
        ImportReport report = new LegacyImporter(new JsonDAOFactory(folder)).importFolder(Path.of("data/demo/legacy"));
        assertTrue(report.succeeded(), report.summary());

        JsonDAOFactory reloaded = new JsonDAOFactory(folder);          // σαν νέα εκκίνηση της εφαρμογής

        assertEquals(5, reloaded.getPortDAO().findAll().size());
        assertEquals(4, reloaded.getShipDAO().findAll().size());
        assertEquals(16, reloaded.getRouteDAO().findAll().size());
        assertEquals(3, reloaded.getAgencyDAO().findAll().size());
        assertEquals(150, reloaded.getUserDAO().findAll().size());

        // Η γραμμή δείχνει στα ίδια αντικείμενα λιμανιών/πλοίου με τα DAO τους.
        Route t201 = reloaded.getRouteDAO().findById("T201").orElseThrow();
        assertSame(reloaded.getPortDAO().findById("HER").orElseThrow(), t201.getDeparturePort());
        assertSame(reloaded.getPortDAO().findById("PIR").orElseThrow(), t201.getArrivalPort());
        assertSame(reloaded.getShipDAO().findById("ELY").orElseThrow(), t201.getDefaultShip());
        assertEquals(LocalTime.of(21, 0), t201.getDepartureTime());
        assertEquals("TUE,THU,SAT", reloaded.getRouteDAO().findById("T203").orElseThrow().getDaysOfWeek());
        assertEquals(LocalDate.of(2027, 9, 30), t201.getValidTo());
        RouteTariff cabin = t201.getRouteTariffs().stream()
                .filter(t -> t.getCategoryName().equals("CABIN_4_BED") && t.getSeason() == Season.HIGH)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("270.00"), cabin.getBasePrice());

        Ship ely = reloaded.getShipDAO().findById("ELY").orElseThrow();
        assertEquals(Duration.ofHours(2), ely.getGettingReadyTime());
        assertEquals(Duration.ofHours(1), reloaded.getShipDAO().findById("ARA").orElseThrow().getGettingReadyTime());
        assertEquals(4, ely.getSeatCapacities().size());
        assertEquals(3, ely.getVehicleCapacities().size());
        Agency mint = reloaded.getAgencyDAO().findById("MINT").orElseThrow();
        assertEquals(new BigDecimal("20000.00"), mint.getWallet().getCreditLimit());
    }

    @Test
    void everyUserRoleAndPaymentMethodsSurviveReload() {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        Port chania = new Port("CHQ", "Χανιά", "Κρήτη", new BigDecimal("2.50"));
        daos.getPortDAO().save("CHQ", chania);
        Customer customer = new Customer("maria", "secret1", "Μαρία Π.", "maria@example.gr", "6900000000",
                "ΑΦΜ 123", ChannelType.SMS);
        customer.addPaymentMethod(new PaymentMethod(PaymentMethodType.CARD, "**** 4242", true));
        daos.getUserDAO().save("maria", customer);
        daos.getUserDAO().save("staff1", new PortStaff("staff1", "pw1234", "S-01", chania));
        daos.getUserDAO().save("admin", new Admin("admin", "admin1", "A-01"));

        JsonDAOFactory reloaded = new JsonDAOFactory(folder);
        List<User> users = reloaded.getUserDAO().findAll();

        assertEquals(List.of("maria", "staff1", "admin"), users.stream().map(User::getUsername).toList());
        Customer maria = assertInstanceOf(Customer.class, users.get(0));
        assertEquals(ChannelType.SMS, maria.getNotificationChannel());
        assertEquals("**** 4242", maria.getPaymentMethods().get(0).getDetails());
        PortStaff staff = assertInstanceOf(PortStaff.class, users.get(1));
        assertSame(reloaded.getPortDAO().findById("CHQ").orElseThrow(), staff.getPort());
        assertEquals(new BigDecimal("2.50"), staff.getPort().getPortFee());
        assertEquals("A-01", assertInstanceOf(Admin.class, users.get(2)).getAdminId());
    }

    @Test
    void deleteIsWrittenToTheFile() {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        daos.getPortDAO().save("CHQ", new Port("CHQ", "Χανιά", "Κρήτη", BigDecimal.ZERO));
        daos.getPortDAO().save("PIR", new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.ZERO));
        daos.getPortDAO().delete("CHQ");

        assertEquals(List.of("PIR"), new JsonDAOFactory(folder).getPortDAO().findAll().stream()
                .map(Port::getPortCode).toList());
    }

    @Test
    void routeNeedsItsPortsAndShipSavedFirst() {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        Ship ship = new Ship("S1", "Κρήτη ΙΙ", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 10));
        daos.getShipDAO().save("S1", ship);
        Port a = new Port("A", "Α", "Α", BigDecimal.ZERO);
        Port b = new Port("B", "Β", "Β", BigDecimal.ZERO);
        daos.getPortDAO().save("A", a);                           // το B δεν αποθηκεύτηκε
        Route route = new Route("R1", LocalTime.NOON, Duration.ofHours(2), "MON",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), true, a, b, ship);
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.LOW, BigDecimal.TEN, null));

        assertThrows(IllegalArgumentException.class, () -> daos.getRouteDAO().save("R1", route));
        assertTrue(daos.getRouteDAO().findAll().isEmpty());
        assertFalse(Files.exists(folder.resolve("routes.json")));
    }

    @Test
    void brokenFileStopsStartupWithItsName() throws IOException {
        Files.writeString(folder.resolve("ships.json"), "{\"KYD\": {\"shipId\": \"KYD\"");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> new JsonDAOFactory(folder));
        assertTrue(error.getMessage().startsWith("Άκυρο αρχείο ships.json"), error.getMessage());
    }

    @Test
    void tripsAreReloadedWithTheSameRouteAndShipReferences() {
        new LegacyImporter(new JsonDAOFactory(folder)).importFolder(Path.of("data/demo/legacy"));
        JsonDAOFactory daos = new JsonDAOFactory(folder);

        int created = new TimetableGenerator(daos.getRouteDAO(), daos.getTripDAO())
                .createTrips(LocalDate.of(2027, 7, 6), LocalDate.of(2027, 7, 6));

        assertEquals(8, created);          // 6 καθημερινά πρότυπα + T401/T402 την Τρίτη
        assertTrue(Files.exists(folder.resolve("trips.json")));
        JsonDAOFactory reopened = new JsonDAOFactory(folder);
        var restored = reopened.getTripDAO().findById("T101-20270706").orElseThrow();
        assertSame(reopened.getRouteDAO().findById("T101").orElseThrow(), restored.getRoute());
        assertSame(reopened.getShipDAO().findById(restored.getShip().getShipId()).orElseThrow(), restored.getShip());
        assertEquals(0, new TimetableGenerator(reopened.getRouteDAO(), reopened.getTripDAO())
                .createTrips(LocalDate.of(2027, 7, 6), LocalDate.of(2027, 7, 6)));
    }

    @Test
    void committedDemoSeedLoads() {
        JsonDAOFactory seed = new JsonDAOFactory(Path.of("data/demo/seed"));

        assertEquals(16, seed.getRouteDAO().findAll().size());
        assertEquals(150, seed.getUserDAO().findAll().size());
        assertEquals("CHQ", seed.getRouteDAO().findById("T101").orElseThrow().getDeparturePort().getPortCode());
    }

    @Test
    void invalidRecordInTheFileIsRejectedOnLoad() throws IOException {
        // Συντακτικά σωστό JSON, αλλά πλοίο χωρίς χωρητικότητες: το save δεν θα το δεχόταν.
        Files.writeString(folder.resolve("ships.json"),
                "{\"S1\": {\"shipId\":\"S1\",\"name\":\"X\",\"gettingReadyMinutes\":60,\"seats\":{},\"vehicles\":{}}}");

        assertThrows(IllegalStateException.class, () -> new JsonDAOFactory(folder));
    }

    @Test
    void routeMustUseTheStoredPortObjects() {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        Ship ship = new Ship("S1", "Κρήτη ΙΙ", Duration.ofHours(1));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 10));
        daos.getShipDAO().save("S1", ship);
        daos.getPortDAO().save("A", new Port("A", "Α", "Α", BigDecimal.ZERO));
        daos.getPortDAO().save("B", new Port("B", "Β", "Β", BigDecimal.ZERO));
        Port copyOfA = new Port("A", "Α", "Α", BigDecimal.ZERO);          // ίδιος κωδικός, άλλο αντικείμενο
        Route route = new Route("R1", LocalTime.NOON, Duration.ofHours(2), "MON", LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 12, 31), true, copyOfA, daos.getPortDAO().findById("B").orElseThrow(), ship);
        route.addRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.LOW, BigDecimal.TEN, null));

        assertThrows(IllegalArgumentException.class, () -> daos.getRouteDAO().save("R1", route));
    }

    @Test
    void mismatchedKeyAndEntityIdAreRejected() throws IOException {
        JsonDAOFactory daos = new JsonDAOFactory(folder);
        assertThrows(IllegalArgumentException.class,
                () -> daos.getPortDAO().save("WRONG", new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.ZERO)));

        Files.writeString(folder.resolve("ports.json"),
                "{\"WRONG\": {\"portCode\":\"CHQ\",\"name\":\"Σούδα\",\"location\":\"Χανιά\",\"portFee\":\"0.00\"}}");
        assertThrows(IllegalStateException.class, () -> new JsonDAOFactory(folder));
    }
}
