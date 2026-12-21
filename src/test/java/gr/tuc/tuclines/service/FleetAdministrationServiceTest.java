package gr.tuc.tuclines.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.dao.memory.InMemoryDAOFactory;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.BookingRequest;
import gr.tuc.tuclines.interfaces.PaymentRequest;
import gr.tuc.tuclines.model.network.*;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.SystemConfig;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.policy.StandardRefundPolicy;
import gr.tuc.tuclines.service.FleetAdministrationService.ShipSpec;
import gr.tuc.tuclines.service.FleetAdministrationService.TariffSpec;
import gr.tuc.tuclines.simulation.SystemClock;

class FleetAdministrationServiceTest {
    private InMemoryDAOFactory daos;
    private TripInventoryService inventory;
    private FleetAdministrationService fleet;
    private Route route;
    private Ship ship;

    @BeforeEach
    void setUp() {
        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 1, 10, 0));
        daos = new InMemoryDAOFactory();
        Port chq = new Port("CHQ", "Σούδα", "Χανιά", BigDecimal.valueOf(3));
        Port pir = new Port("PIR", "Πειραιάς", "Αττική", BigDecimal.valueOf(4));
        daos.getPortDAO().save("CHQ", chq);
        daos.getPortDAO().save("PIR", pir);

        ship = new Ship("KYD", "Κύδων", Duration.ofMinutes(30));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.NUMBERED_SEAT, 40));
        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 20));
        daos.getShipDAO().save("KYD", ship);

        Ship backupShip = new Ship("ITA", "Ιταλία", Duration.ofMinutes(30));
        backupShip.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 120));
        backupShip.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 25));
        daos.getShipDAO().save("ITA", backupShip);

        route = new Route("T101", LocalTime.of(21, 0), Duration.ofHours(6), "DAILY",
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31), Boolean.TRUE, chq, pir, ship);
        route.putRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.HIGH, BigDecimal.valueOf(35), null));
        route.putRouteTariff(new RouteTariff(TariffCategoryType.SEAT, "DECK", Season.LOW, BigDecimal.valueOf(25), null));
        route.putRouteTariff(new RouteTariff(TariffCategoryType.VEHICLE, "CAR", Season.HIGH, BigDecimal.valueOf(70), null));
        daos.getRouteDAO().save("T101", route);

        Trip julyTrip = route.scheduleTrip("T101-20270706",
                LocalDateTime.of(2027, 7, 6, 21, 0), LocalDateTime.of(2027, 7, 7, 3, 0), ship);
        daos.getTripDAO().save(julyTrip.getTripCode(), julyTrip);

        daos.getUserDAO().save("admin", new Admin("admin", "pass", "ADM-1"));
        inventory = new TripInventoryService(daos.getTripDAO());
        fleet = new FleetAdministrationService(daos, inventory, () -> "admin", new SystemConfig(5, 3, 30));
    }

    @AfterEach
    void resetClock() {
        SystemClock.getInstance().useRealTime();
    }

    @Test
    void deleteTariffAllowsUnusedSeasonOnActiveRouteAndBlocksUsedOrLastTariff() {
        fleet.deleteTariff(new TariffSpec("T101", TariffCategoryType.SEAT, "DECK", Season.LOW,
                BigDecimal.valueOf(25), null));
        assertFalse(route.getRouteTariffs().stream()
                .anyMatch(t -> t.getSeason() == Season.LOW && "DECK".equals(t.getCategoryName())));

        assertThrows(IllegalStateException.class, () -> fleet.deleteTariff(
                new TariffSpec("T101", TariffCategoryType.SEAT, "DECK", Season.HIGH, BigDecimal.valueOf(35), null)));

        daos.getTripDAO().delete("T101-20270706");
        fleet.deleteTariff(new TariffSpec("T101", TariffCategoryType.VEHICLE, "CAR", Season.HIGH,
                BigDecimal.valueOf(70), null));
        assertThrows(IllegalStateException.class, () -> fleet.deleteTariff(
                new TariffSpec("T101", TariffCategoryType.SEAT, "DECK", Season.HIGH, BigDecimal.valueOf(35), null)));
    }

    @Test
    void saveShipIgnoresCompletedTripsAndChecksTurnaroundOverlaps() throws BookingException {
        Customer customer = new Customer("c1", "pass", "Πελάτης", null, "c1@test.gr", "690", ChannelType.EMAIL);
        daos.getUserDAO().save("c1", customer);
        Trip completedTrip = route.scheduleTrip("T101-20270702",
                LocalDateTime.of(2027, 7, 2, 10, 0), LocalDateTime.of(2027, 7, 2, 16, 0), ship);
        daos.getTripDAO().save(completedTrip.getTripCode(), completedTrip);

        var bookings = new BookingLifecycleService(daos, inventory, new TariffPricingService(daos.getTripDAO()),
                new gr.tuc.tuclines.service.stub.StubPaymentService(SystemClock.getInstance().asClock()),
                new StandardRefundPolicy());
        var passengers = java.util.Collections.nCopies(5, ServiceFixtures.adult("Επιβάτης", SeatCategory.DECK));
        var pending = bookings.createBooking(new BookingRequest(completedTrip.getTripCode(), "T101",
                completedTrip.getDepartureDateTime().toLocalDate(), "c1", passengers, List.of(), null));
        bookings.confirmBooking(pending.bookingCode(),
                new PaymentRequest(pending.bookingCode(), pending.quote().totalAmount(), PaymentMethodType.CARD));
        completedTrip.setStatus(TripStatus.COMPLETED);

        fleet.saveShip(new ShipSpec("KYD", "Κύδων", 30,
                Map.of(SeatCategory.DECK, 2, SeatCategory.NUMBERED_SEAT, 1),
                Map.of(VehicleCategory.CAR, 2)));
        assertEquals(2, ship.getSeatCapacities().stream()
                .filter(c -> c.getSeatCategory() == SeatCategory.DECK).findFirst().orElseThrow().getTotalSeats());

        Trip tightNext = route.scheduleTrip("T101-20270707",
                LocalDateTime.of(2027, 7, 7, 3, 45), LocalDateTime.of(2027, 7, 7, 9, 45), ship);
        daos.getTripDAO().save(tightNext.getTripCode(), tightNext);

        assertThrows(IllegalStateException.class, () -> fleet.saveShip(new ShipSpec("KYD", "Κύδων", 60,
                Map.of(SeatCategory.DECK, 2), Map.of(VehicleCategory.CAR, 2))));
    }

    @Test
    void assignShipBlocksWithinCheckInWindowAndRejectsBlankShipSpecs() {
        assertThrows(IllegalArgumentException.class, () -> fleet.createShip(new ShipSpec(" ", "Test", 10,
                Map.of(SeatCategory.DECK, 10), Map.of())));
        assertThrows(IllegalArgumentException.class, () -> fleet.saveTariff(
                new TariffSpec("T101", null, "DECK", Season.HIGH, BigDecimal.TEN, null)));

        SystemClock.getInstance().setTime(LocalDateTime.of(2027, 7, 6, 18, 30));
        assertThrows(IllegalStateException.class, () -> fleet.assignShip("T101-20270706", "ITA"));
    }
}
