package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

class NetworkChildCollectionTest {

    private static Ship ship() {
        return ship("S1");
    }

    private static Ship ship(String id) {
        return new Ship(id, null, null);
    }

    private static Route route() {
        return route("R1");
    }

    private static Route route(String code) {
        return new Route(code, null, null, null, null, null, Boolean.TRUE,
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
    void lastRequiredChildCannotBeRemoved() {
        Ship ship = ship();
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        ShipVehicleCapacity car = new ShipVehicleCapacity(VehicleCategory.CAR, 40);
        ship.addSeatCapacity(deck);
        ship.addVehicleCapacity(car);

        assertThrows(IllegalStateException.class, () -> ship.removeSeatCapacity(deck));
        assertThrows(IllegalStateException.class, () -> ship.removeVehicleCapacity(car));
        assertEquals(List.of(deck), ship.getSeatCapacities());
        assertEquals(List.of(car), ship.getVehicleCapacities());

        Route route = route();
        RouteTariff highDeck = tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH);
        route.addRouteTariff(highDeck);

        assertThrows(IllegalStateException.class, () -> route.removeRouteTariff(highDeck));
        assertEquals(List.of(highDeck), route.getRouteTariffs());
    }

    @Test
    void nonLastChildrenCanBeRemoved() {
        Ship ship = ship();
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        ShipSeatCapacity cabin = new ShipSeatCapacity(SeatCategory.CABIN_2_BED, 8);
        ship.addSeatCapacity(deck);
        ship.addSeatCapacity(cabin);
        ship.removeSeatCapacity(cabin);
        assertEquals(List.of(deck), ship.getSeatCapacities());

        ShipVehicleCapacity car = new ShipVehicleCapacity(VehicleCategory.CAR, 40);
        ShipVehicleCapacity truck = new ShipVehicleCapacity(VehicleCategory.TRUCK, 20);
        ship.addVehicleCapacity(car);
        ship.addVehicleCapacity(truck);
        ship.removeVehicleCapacity(truck);
        assertEquals(List.of(car), ship.getVehicleCapacities());

        Route route = route();
        RouteTariff highDeck = tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH);
        RouteTariff lowDeck = tariff(TariffCategoryType.SEAT, "DECK", Season.LOW);
        route.addRouteTariff(highDeck);
        route.addRouteTariff(lowDeck);
        route.removeRouteTariff(lowDeck);
        assertEquals(List.of(highDeck), route.getRouteTariffs());
    }

    @Test
    void removingNullOrAbsentChildIsNoOp() {
        Ship ship = ship();
        Route route = route();

        assertDoesNotThrow(() -> ship.removeSeatCapacity(null));
        assertDoesNotThrow(() -> ship.removeVehicleCapacity(null));
        assertDoesNotThrow(() -> route.removeRouteTariff(null));
        assertDoesNotThrow(() -> ship.removeSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 1)));
        assertDoesNotThrow(() -> route.removeRouteTariff(
                tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH)));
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

    @Test
    void compositionChildrenCannotBeSharedBetweenOwners() {
        Ship first = ship("S1");
        Ship second = ship("S2");
        Route firstRoute = route("R1");
        Route secondRoute = route("R2");
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        ShipVehicleCapacity car = new ShipVehicleCapacity(VehicleCategory.CAR, 40);
        RouteTariff highDeck = tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH);

        first.addSeatCapacity(deck);
        first.addVehicleCapacity(car);
        firstRoute.addRouteTariff(highDeck);

        assertThrows(IllegalStateException.class, () -> second.addSeatCapacity(deck));
        assertThrows(IllegalStateException.class, () -> second.addVehicleCapacity(car));
        assertThrows(IllegalStateException.class, () -> secondRoute.addRouteTariff(highDeck));

        assertEquals(List.of(deck), first.getSeatCapacities());
        assertTrue(second.getSeatCapacities().isEmpty());
        assertEquals(List.of(car), first.getVehicleCapacities());
        assertTrue(second.getVehicleCapacities().isEmpty());
        assertEquals(List.of(highDeck), firstRoute.getRouteTariffs());
        assertTrue(secondRoute.getRouteTariffs().isEmpty());
    }

    @Test
    void removedChildCanBeAddedToAnotherOwner() {
        Ship first = ship("S1");
        Ship second = ship("S2");
        ShipSeatCapacity deck = new ShipSeatCapacity(SeatCategory.DECK, 100);
        first.addSeatCapacity(deck);
        first.addSeatCapacity(new ShipSeatCapacity(SeatCategory.CABIN_2_BED, 8));

        first.removeSeatCapacity(deck);
        second.addSeatCapacity(deck);

        assertEquals(List.of(deck), second.getSeatCapacities());
        assertTrue(first.getSeatCapacities().stream().noneMatch(candidate -> candidate == deck));
    }

    @Test
    void validateRequiresAtLeastOneOfEachRequiredChild() {
        Ship ship = ship();
        assertThrows(IllegalStateException.class, ship::validate);

        ship.addSeatCapacity(new ShipSeatCapacity(SeatCategory.DECK, 100));
        assertThrows(IllegalStateException.class, ship::validate);

        Ship vehiclesOnly = ship("S2");
        vehiclesOnly.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        assertThrows(IllegalStateException.class, vehiclesOnly::validate);

        ship.addVehicleCapacity(new ShipVehicleCapacity(VehicleCategory.CAR, 40));
        assertDoesNotThrow(ship::validate);

        Route route = route();
        assertThrows(IllegalStateException.class, route::validate);

        route.addRouteTariff(tariff(TariffCategoryType.SEAT, "DECK", Season.HIGH));
        assertDoesNotThrow(route::validate);
    }
}
