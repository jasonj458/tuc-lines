package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import gr.tuc.tuclines.dao.memory.InMemoryTripDAO;
import gr.tuc.tuclines.interfaces.RouteDAO;
import gr.tuc.tuclines.interfaces.ShipDAO;
import gr.tuc.tuclines.interfaces.TripDAO;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.network.TripStatus;

final class JsonTripDAO implements TripDAO {
    private final JsonSnapshots<Snapshot> file;
    private final InMemoryTripDAO runtime = new InMemoryTripDAO();
    private final RouteDAO routes;
    private final ShipDAO ships;
    private final gr.tuc.tuclines.interfaces.TripStatusListener persist = (trip, previous, current) ->
            save(trip.getTripCode(), trip);

    JsonTripDAO(Path path, RouteDAO routes, ShipDAO ships) {
        this.routes = routes;
        this.ships = ships;
        file = new JsonSnapshots<>(path, Snapshot.class, Snapshot::code);
        for (Snapshot entry : file.findAll()) {
            var route = routes.findById(entry.route()).orElseThrow();
            var ship = ships.findById(entry.ship()).orElseThrow();
            var originalArrival = entry.originalDeparture().plus(Duration.between(entry.departure(), entry.arrival()));
            Trip trip = route.scheduleTrip(entry.code(), entry.originalDeparture(), originalArrival, ship);
            trip.reschedule(entry.departure(), entry.arrival());
            trip.setActualDepartureTime(entry.actualDeparture());
            trip.setActualArrivalTime(entry.actualArrival());
            trip.setCancellationReason(entry.cancellation());
            trip.setStatus(entry.status());
            runtime.save(entry.code(), trip);
            trip.attach(persist);
        }
    }

    @Override
    public Optional<Trip> findById(String code) {
        return runtime.findById(code);
    }

    @Override
    public List<Trip> findAll() {
        return runtime.findAll();
    }

    @Override
    public List<Trip> findByRouteAndDate(String route, LocalDate date) {
        return runtime.findByRouteAndDate(route, date);
    }

    @Override
    public synchronized void save(String code, Trip trip) {
        var storedRoute = routes.findById(trip.getRoute().getRouteCode())
                .orElseThrow(() -> new IllegalStateException("Άγνωστη γραμμή " + trip.getRoute().getRouteCode()));
        if (storedRoute != trip.getRoute()) {
            throw new IllegalStateException("Η γραμμή του δρομολογίου δεν αντιστοιχεί στο RouteDAO.");
        }
        var storedShip = ships.findById(trip.getShip().getShipId())
                .orElseThrow(() -> new IllegalStateException("Άγνωστο πλοίο " + trip.getShip().getShipId()));
        if (storedShip != trip.getShip()) {
            throw new IllegalStateException("Το πλοίο του δρομολογίου δεν αντιστοιχεί στο ShipDAO.");
        }
        boolean first = runtime.findById(code).isEmpty();
        if (!first && runtime.findById(code).orElseThrow() != trip) {
            runtime.save(code, trip);             // ο ίδιος έλεγχος μοναδικότητας και αποσύνδεση του αντιγράφου
        }
        runtime.save(code, trip);
        file.save(code, new Snapshot(trip.getTripCode(), trip.getRoute().getRouteCode(), trip.getShip().getShipId(),
                trip.getOriginalDepartureDateTime(), trip.getDepartureDateTime(), trip.getArrivalDateTime(),
                trip.getActualDepartureTime(), trip.getActualArrivalTime(), trip.getCancellationReason(), trip.getStatus()));
        if (first) {
            trip.attach(persist);
        }
    }

    @Override
    public synchronized void delete(String code) {
        file.delete(code);
        runtime.findById(code).ifPresent(trip -> trip.detach(persist));
        runtime.delete(code);
    }

    private record Snapshot(String code, String route, String ship, LocalDateTime originalDeparture,
            LocalDateTime departure, LocalDateTime arrival, LocalDateTime actualDeparture,
            LocalDateTime actualArrival, String cancellation, TripStatus status) { }
}
