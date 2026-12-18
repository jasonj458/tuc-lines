package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class NetworkEqualityTest {

    private static Port port(String code) {
        return NetworkFixtures.port(code);
    }

    private static Ship ship(String id) {
        return NetworkFixtures.bareShip(id);
    }

    private static Route route(String code) {
        return NetworkFixtures.bareRoute(code);
    }

    private static Trip trip(String code, Route route) {
        return NetworkFixtures.trip(route, code);
    }

    @Test
    void keysDefineEquality() {
        assertEquals(port("P1"), port("P1"));
        assertEquals(ship("S1"), ship("S1"));
        assertEquals(route("R1"), route("R1"));
        assertEquals(trip("T1", route("R1")), trip("T1", route("R2")));

        assertEquals(port("P1").hashCode(), port("P1").hashCode());
        assertEquals(ship("S1").hashCode(), ship("S1").hashCode());
        assertEquals(route("R1").hashCode(), route("R1").hashCode());
        assertEquals(trip("T1", route("R1")).hashCode(), trip("T1", route("R2")).hashCode());

        assertNotEquals(port("P1"), port("P2"));
        assertNotEquals(ship("S1"), ship("S2"));
        assertNotEquals(route("R1"), route("R2"));
        assertNotEquals(trip("T1", route("R1")), trip("T2", route("R1")));
    }
}
