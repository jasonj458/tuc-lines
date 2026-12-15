package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class NetworkChildCollectionTest {

    private static Ship ship() {
        return new Ship("S1", null, null);
    }

    private static Route route() {
        return new Route("R1", null, null, null, null, null, Boolean.TRUE,
                new Port("DEP", null, null, null), new Port("ARR", null, null, null), ship());
    }

    private static RouteTariff tariff(TariffCategoryType categoryType, String categoryName, Season season) {
        return new RouteTariff(categoryType, categoryName, season, BigDecimal.ONE, BigDecimal.ZERO);
    }

    @Test
    void duplicateSeatCategoryIsRejected() {
        Ship ship = ship();
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        ship.addSeatCapacity(deck);

        assertThrows(IllegalArgumentException.class,
                () -> ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 200)));

        assertEquals(1, ship.getSeatCapacities().size());
        assertSame(deck, ship.getSeatCapacities().get(0));

        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_2_BED, 8));
        assertEquals(2, ship.getSeatCapacities().size());
    }

    @Test
    void readdingSameSeatCapacityIsNoOp() {
        Ship ship = ship();
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        ship.addSeatCapacity(deck);

        ship.addSeatCapacity(deck);

        assertEquals(1, ship.getSeatCapacities().size());
        assertSame(deck, ship.getSeatCapacities().get(0));
    }

    @Test
    void duplicateVehicleCategoryIsRejected() {
        Ship ship = ship();
        ShipVehicleCapacity car = new ShipVehicleCapacity(VehicleCategory.CAR, 40);
        ship.addVehicleCapacity(car);

        assertThrows(IllegalArgumentException.class,
                () -> ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 50)));

        assertEquals(1, ship.getVehicleCapacities().size());
        assertSame(car, ship.getVehicleCapacities().get(0));
    }

    @Test
    void duplicateTariffKeyIsRejected() {
        Route route = route();
        RouteTariff highDeck = tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH);
        route.addRouteTariff(highDeck);

        assertThrows(IllegalArgumentException.class,
                () -> route.addRouteTariff(tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH)));

        assertEquals(1, route.getRouteTariffs().size());
        assertSame(highDeck, route.getRouteTariffs().get(0));

        route.addRouteTariff(tariff(TariffCategoryType.SEAT, "DECK", Season.LOW));
        route.addRouteTariff(tariff(TariffCategoryType.VEHICLE, "DECK", Season.HIGH));
        assertEquals(3, route.getRouteTariffs().size());
    }

    @Test
    void childListViewsCannotBeMutatedOrGrowBehindTheCaller() {
        Ship ship = ship();
        Route route = route();
        List<ShipSeatCapacity> seats = ship.getSeatCapacities();
        List<ShipVehicleCapacity> vehicles = ship.getVehicleCapacities();
        List<RouteTariff> tariffs = route.getRouteTariffs();

        assertThrows(UnsupportedOperationException.class,
                () -> seats.add(new ShipSeatCapacity(SeatCategory.DECK, 100)));
        assertThrows(UnsupportedOperationException.class,
                () -> vehicles.add(new ShipVehicleCapacity(VehicleCategory.CAR, 40)));
        assertThrows(UnsupportedOperationException.class,
                () -> tariffs.add(tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH)));

        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        assertEquals(0, seats.size());
    }

    @Test
    void nullChildrenAreRejected() {
        Ship ship = ship();
        Route route = route();

        assertThrows(NullPointerException.class, () -> ship.addSeatCapacity(null));
        assertThrows(NullPointerException.class, () -> ship.addVehicleCapacity(null));
        assertThrows(NullPointerException.class, () -> route.addRouteTariff(null));
    }
}
