package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class NetworkEqualityTest {

    private static Port port(String code) {
        return new Port(code, null, null, null);
    }

    private static Ship ship(String id) {
        return new Ship(id, null, null);
    }

    private static Route route(String code) {
        return new Route(code, null, null, null, null, null, Boolean.TRUE,
                port("DEP"), port("ARR"), ship("S1"));
    }

    private static Trip trip(String code, Route route) {
        return route.scheduleTrip(code, null, null, ship("S1"));
    }

    @Test
    void nullKeysAreEqualOnlyToTheSameInstance() {
        Port port = port(null);
        Ship ship = ship(null);
        Route route = route(null);

        assertEquals(port, port);
        assertEquals(ship, ship);
        assertEquals(route, route);

        assertNotEquals(port(null), port(null));
        assertNotEquals(ship(null), ship(null));
        assertNotEquals(route(null), route(null));
    }

    @Test
    void nonNullKeysStillDefineEquality() {
        assertEquals(port("P1"), port("P1"));
        assertEquals(ship("S1"), ship("S1"));
        assertEquals(route("R1"), route("R1"));
        assertEquals(trip("T1", route("R1")), trip("T1", route("R2")));

        assertNotEquals(port("P1"), port("P2"));
        assertNotEquals(ship("S1"), ship("S2"));
        assertNotEquals(route("R1"), route("R2"));
        assertNotEquals(trip("T1", route("R1")), trip("T2", route("R1")));
    }
}
