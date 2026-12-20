package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.network.*;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.simulation.SystemClock;

/** Διαχείριση πλοίων, ανάθεσης πλοίου και ναύλων με έλεγχο ρόλου και χωρητικότητας. */
public final class FleetAdministrationService {
    public record ShipSpec(String id, String name, int readyMinutes, Map<SeatCategory, Integer> seats,
            Map<VehicleCategory, Integer> vehicles) {
        public ShipSpec {
            seats = Map.copyOf(seats);
            vehicles = Map.copyOf(vehicles);
        }
    }

    public record TariffSpec(String route, TariffCategoryType type, String category, Season season,
            BigDecimal fare, BigDecimal residentDiscount) { }

    public record TripSpec(String code, String ship, String departure) { }

    public record Overview(List<ShipSpec> ships, List<String> routes, Set<String> inactiveRoutes,
            List<TariffSpec> tariffs, List<TripSpec> trips) { }

    private final DAOFactory daos;
    private final TripInventoryService inventory;
    private final Supplier<String> session;

    public FleetAdministrationService(DAOFactory daos, TripInventoryService inventory, Supplier<String> session) {
        this.daos = daos;
        this.inventory = inventory;
        this.session = session;
    }

    public synchronized Overview overview() {
        requireAdmin();
        var routes = daos.getRouteDAO().findAll();
        var tariffs = new ArrayList<TariffSpec>();
        for (Route route : routes) {
            for (RouteTariff tariff : route.getRouteTariffs()) {
                tariffs.add(new TariffSpec(route.getRouteCode(), tariff.getCategoryType(), tariff.getCategoryName(),
                        tariff.getSeason(), tariff.getBasePrice(), tariff.getResidentDiscountPct()));
            }
        }
        return new Overview(daos.getShipDAO().findAll().stream().map(FleetAdministrationService::readShip).toList(),
                routes.stream().map(Route::getRouteCode).toList(),
                routes.stream().filter(route -> !Boolean.TRUE.equals(route.getIsActive()))
                        .map(Route::getRouteCode).collect(java.util.stream.Collectors.toUnmodifiableSet()),
                List.copyOf(tariffs),
                daos.getTripDAO().findAll().stream().filter(trip -> trip.getStatus() == TripStatus.SCHEDULED
                        && SystemClock.getInstance().now().isBefore(trip.getDepartureDateTime()))
                        .map(trip -> new TripSpec(trip.getTripCode(),
                        trip.getShip().getShipId(), trip.getDepartureDateTime().toString())).toList());
    }

    public synchronized void createShip(ShipSpec spec) throws BookingException {
        requireAdmin();
        if (daos.getShipDAO().findById(spec.id()).isPresent()) {
            throw new IllegalArgumentException("Ο κωδικός πλοίου χρησιμοποιείται ήδη.");
        }
        saveShip(spec);
    }

    public synchronized void saveShip(ShipSpec spec) throws BookingException {
        requireAdmin();
        Ship next = buildShip(spec);
        Ship existing = daos.getShipDAO().findById(spec.id()).orElse(null);
        if (existing == null) {
            if (daos.getShipDAO().findAll().size() >= 4) {
                throw new IllegalStateException("Ο στόλος μπορεί να περιλαμβάνει έως τέσσερα πλοία.");
            }
            daos.getShipDAO().save(spec.id(), next);
            return;
        }
        Ship previous = buildShip(readShip(existing));
        var sailings = daos.getTripDAO().findAll().stream().filter(trip -> trip.getShip().equals(existing)).toList();
        inventory.withCompatibleShip(sailings, next, () -> {
            existing.applySpecifications(next);
            try {
                daos.getShipDAO().save(existing.getShipId(), existing);
            } catch (RuntimeException failure) {
                existing.applySpecifications(previous);
                throw failure;
            }
        });
    }

    public synchronized void deleteShip(String id) {
        requireAdmin();
        Ship vessel = ship(id);
        if (daos.getRouteDAO().findAll().stream().anyMatch(route -> route.getDefaultShip().equals(vessel))
                || daos.getTripDAO().findAll().stream().anyMatch(trip -> trip.getShip().equals(vessel))) {
            throw new IllegalStateException("Το πλοίο χρησιμοποιείται από γραμμή ή δρομολόγιο.");
        }
        daos.getShipDAO().delete(id);
    }

    public synchronized void assignShip(String tripCode, String shipCode) throws BookingException {
        requireAdmin();
        Trip trip = daos.getTripDAO().findById(tripCode)
                .orElseThrow(() -> new IllegalArgumentException("Άγνωστο δρομολόγιο."));
        Ship next = ship(shipCode);
        synchronized (trip) {
            Ship previous = trip.getShip();
            if (previous.equals(next)) {
                return;
            }
            if (trip.getStatus() != TripStatus.SCHEDULED
                    || !SystemClock.getInstance().now().isBefore(trip.getDepartureDateTime())) {
                throw new IllegalStateException("Αλλαγή πλοίου επιτρέπεται μόνο σε μελλοντικό προγραμματισμένο δρομολόγιο.");
            }
            boolean overlaps = daos.getTripDAO().findAll().stream().anyMatch(other -> other != trip
                    && other.getShip().equals(next) && other.getStatus() != TripStatus.CANCELLED
                    && trip.getDepartureDateTime().isBefore(other.getArrivalDateTime().plus(next.getGettingReadyTime()))
                    && other.getDepartureDateTime().isBefore(trip.getArrivalDateTime().plus(next.getGettingReadyTime())));
            if (overlaps) {
                throw new IllegalStateException("Το πλοίο έχει άλλο δρομολόγιο στο ίδιο χρονικό διάστημα.");
            }
            inventory.withCompatibleShip(List.of(trip), next, () -> {
                trip.changeShip(next);
                try {
                    daos.getTripDAO().save(tripCode, trip);
                } catch (RuntimeException failure) {
                    trip.changeShip(previous);
                    throw failure;
                }
            });
        }
    }

    public synchronized void saveTariff(TariffSpec spec) {
        requireAdmin();
        Route route = route(spec.route());
        if (spec.type() == TariffCategoryType.SEAT) {
            SeatCategory.valueOf(spec.category());
        } else {
            VehicleCategory.valueOf(spec.category());
        }
        if (spec.fare() == null || spec.fare().signum() < 0 || spec.fare().stripTrailingZeros().scale() > 2
                || (spec.residentDiscount() != null
                        && (spec.residentDiscount().signum() < 0
                                || spec.residentDiscount().compareTo(BigDecimal.valueOf(100)) > 0))) {
            throw new IllegalArgumentException("Έλεγξε τον ναύλο και το ποσοστό έκπτωσης.");
        }
        var next = new RouteTariff(spec.type(), spec.category(), spec.season(), spec.fare(), spec.residentDiscount());
        RouteTariff previous = route.putRouteTariff(next);
        try {
            daos.getRouteDAO().save(route.getRouteCode(), route);
        } catch (RuntimeException failure) {
            if (previous == null) {
                route.removeRouteTariff(next);
            } else {
                route.putRouteTariff(previous);
            }
            throw failure;
        }
    }

    public synchronized void createTariff(TariffSpec spec) {
        requireAdmin();
        if (route(spec.route()).getRouteTariffs().stream().anyMatch(tariff -> matches(tariff, spec))) {
            throw new IllegalArgumentException("Υπάρχει ήδη ναύλος για αυτή την κατηγορία και εποχή.");
        }
        saveTariff(spec);
    }

    public synchronized void deleteTariff(TariffSpec spec) {
        requireAdmin();
        Route route = route(spec.route());
        if (Boolean.TRUE.equals(route.getIsActive())) {
            throw new IllegalStateException("Η διαγραφή ναύλου επιτρέπεται μόνο σε ανενεργή γραμμή.");
        }
        var tariff = route.getRouteTariffs().stream().filter(candidate -> matches(candidate, spec))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Ο ναύλος δεν βρέθηκε."));
        route.removeRouteTariff(tariff);
        try {
            daos.getRouteDAO().save(route.getRouteCode(), route);
        } catch (RuntimeException failure) {
            route.putRouteTariff(tariff);
            throw failure;
        }
    }

    private static boolean matches(RouteTariff tariff, TariffSpec spec) {
        return tariff.getCategoryType() == spec.type() && tariff.getCategoryName().equals(spec.category())
                && tariff.getSeason() == spec.season();
    }

    private static ShipSpec readShip(Ship ship) {
        var seats = new EnumMap<SeatCategory, Integer>(SeatCategory.class);
        var vehicles = new EnumMap<VehicleCategory, Integer>(VehicleCategory.class);
        ship.getSeatCapacities().forEach(capacity -> seats.put(capacity.getSeatCategory(), capacity.getTotalSeats()));
        ship.getVehicleCapacities().forEach(capacity -> vehicles.put(capacity.getVehicleCategory(), capacity.getTotalSpots()));
        return new ShipSpec(ship.getShipId(), ship.getName(), Math.toIntExact(ship.getGettingReadyTime().toMinutes()),
                seats, vehicles);
    }

    private static Ship buildShip(ShipSpec spec) {
        if (spec.readyMinutes() < 0 || spec.seats().values().stream().anyMatch(value -> value < 0)
                || spec.vehicles().values().stream().anyMatch(value -> value < 0)
                || spec.seats().values().stream().noneMatch(value -> value > 0)) {
            throw new IllegalArgumentException("Το πλοίο χρειάζεται θετική χωρητικότητα επιβατών και έγκυρους αριθμούς.");
        }
        var ship = new Ship(spec.id(), spec.name(), Duration.ofMinutes(spec.readyMinutes()));
        for (SeatCategory seat : SeatCategory.values()) {
            ship.addSeatCapacity(new ShipSeatCapacity(seat, spec.seats().getOrDefault(seat, 0)));
        }
        for (VehicleCategory vehicle : VehicleCategory.values()) {
            ship.addVehicleCapacity(new ShipVehicleCapacity(vehicle, spec.vehicles().getOrDefault(vehicle, 0)));
        }
        return ship;
    }

    private Ship ship(String code) {
        return daos.getShipDAO().findById(code).orElseThrow(() -> new IllegalArgumentException("Άγνωστο πλοίο."));
    }

    private Route route(String code) {
        return daos.getRouteDAO().findById(code).orElseThrow(() -> new IllegalArgumentException("Άγνωστη γραμμή."));
    }

    private void requireAdmin() {
        String username = session.get();
        if (username == null || !(daos.getUserDAO().findById(username).orElse(null) instanceof Admin)) {
            throw new IllegalStateException("Απαιτείται σύνδεση διαχειριστή.");
        }
    }
}
