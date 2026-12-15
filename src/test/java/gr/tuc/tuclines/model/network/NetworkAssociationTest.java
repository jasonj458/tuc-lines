package gr.tuc.tuclines.model.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NetworkAssociationTest {

    private static Route route(String code) {
        return new Route(code, null, null, null, null, null, Boolean.TRUE, null, null, null);
    }

    private static Trip trip(String code, Route route) {
        return new Trip(code, null, null, null, null, null, null, TripStatus.SCHEDULED, route, null);
    }

    @Test
    void constructorRegistersTripWithItsRoute() {
        Route route = route("R1");

        Trip trip = trip("T1", route);

        assertSame(route, trip.getRoute());
        assertEquals(1, route.getTrips().size());
        assertSame(trip, route.getTrips().get(0));
    }

    @Test
    void nullRouteIsNotRegistered() {
        Trip trip = trip("T1", null);

        assertNull(trip.getRoute());
    }

    @Test
    void addingTripWithConflictingRouteIsRejected() {
        Route first = route("R1");
        Route second = route("R2");
        Trip trip = trip("T1", first);

        assertThrows(IllegalArgumentException.class, () -> second.addTrip(trip));
        assertSame(first, trip.getRoute());
        assertFalse(second.getTrips().contains(trip));
    }

    @Test
    void addingOrphanTripSetsBothSides() {
        Route route = route("R1");
        Trip trip = trip("T1", null);

        route.addTrip(trip);

        assertSame(route, trip.getRoute());
        assertTrue(route.getTrips().contains(trip));
    }

    @Test
    void removingTripDetachesBothSides() {
        Route route = route("R1");
        Trip trip = trip("T1", route);

        route.removeTrip(trip);

        assertNull(trip.getRoute());
        assertFalse(route.getTrips().contains(trip));
    }

    @Test
    void duplicateAddIsNoOp() {
        Route route = route("R1");
        Trip trip = trip("T1", route);

        route.addTrip(trip);

        assertEquals(1, route.getTrips().size());
    }

    @Test
    void tripsViewCannotBeModifiedDirectly() {
        Route route = route("R1");

        assertThrows(UnsupportedOperationException.class, () -> route.getTrips().add(new Trip()));
    }
}
