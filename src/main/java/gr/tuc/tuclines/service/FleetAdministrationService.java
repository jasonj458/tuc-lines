package gr.tuc.tuclines.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.interfaces.DAOFactory;
import gr.tuc.tuclines.model.network.*;
import gr.tuc.tuclines.model.operations.SystemConfig;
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

    public record PortSpec(String code, String name, BigDecimal portFee) { }

    public record ConfigSpec(int holdMinutes, int checkInOpenHours, int checkInCloseMinutes,
            int passengerSalesCloseMinutes, int vehicleSalesCloseMinutes, int freeCancelDelayMinutes,
            int weatherCancelDelayHours) {
        public ConfigSpec(int holdMinutes, int checkInOpenHours, int checkInCloseMinutes,
                int passengerSalesCloseMinutes, int vehicleSalesCloseMinutes, int freeCancelDelayMinutes) {
            this(holdMinutes, checkInOpenHours, checkInCloseMinutes, passengerSalesCloseMinutes,
                    vehicleSalesCloseMinutes, freeCancelDelayMinutes, 3);
        }
    }

    public record Overview(List<ShipSpec> ships, List<String> routes, Set<String> inactiveRoutes,
            List<TariffSpec> tariffs, List<TripSpec> trips, List<PortSpec> ports, ConfigSpec config) {
        public Overview(List<ShipSpec> ships, List<String> routes, Set<String> inactiveRoutes,
                List<TariffSpec> tariffs, List<TripSpec> trips) {
            this(ships, routes, inactiveRoutes, tariffs, trips, List.of(), null);
        }
    }

    private final DAOFactory daos;
    private final TripInventoryService inventory;
    private final Supplier<String> session;
    private final SystemConfig config;
    private final Consumer<SystemConfig> saveConfig;

    public FleetAdministrationService(DAOFactory daos, TripInventoryService inventory, Supplier<String> session) {
        this(daos, inventory, session, new SystemConfig(5, 3, 30), ignored -> { });
    }

    public FleetAdministrationService(DAOFactory daos, TripInventoryService inventory, Supplier<String> session,
            SystemConfig config) {
        this(daos, inventory, session, config, ignored -> { });
    }

    public FleetAdministrationService(DAOFactory daos, TripInventoryService inventory, Supplier<String> session,
            SystemConfig config, Consumer<SystemConfig> saveConfig) {
        this.daos = daos;
        this.inventory = inventory;
        this.session = session;
        this.config = config == null ? new SystemConfig(5, 3, 30) : config;
        this.saveConfig = saveConfig == null ? ignored -> { } : saveConfig;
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
                        trip.getShip().getShipId(), trip.getDepartureDateTime().toString())).toList(),
                daos.getPortDAO().findAll().stream()
                        .map(port -> new PortSpec(port.getPortCode(), port.getName(), port.getPortFee()))
                        .toList(),
                new ConfigSpec(config.getReservationHoldMinutes(), config.getCheckInOpenHoursBefore(),
                        config.getCheckInCloseMinutesBefore(), config.getPassengerSalesCloseMinutes(),
                        config.getVehicleSalesCloseMinutes(), config.getFreeCancelDelayMinutes(),
                        config.getWeatherCancelDelayHours()));
    }

    public synchronized void updatePortFee(String portCode, BigDecimal portFee) {
        requireAdmin();
        if (portCode == null || portCode.isBlank() || portFee == null || portFee.signum() < 0
                || portFee.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Έλεγξε το λιμάνι και το ποσό του λιμενικού τέλους.");
        }
        Port port = daos.getPortDAO().findById(portCode)
                .orElseThrow(() -> new IllegalArgumentException("Άγνωστο λιμάνι."));
        BigDecimal previous = port.getPortFee();
        port.setPortFee(portFee);
        try {
            daos.getPortDAO().save(port.getPortCode(), port);
        } catch (RuntimeException failure) {
            port.setPortFee(previous);
            throw failure;
        }
    }

    public synchronized void updateSystemConfig(ConfigSpec spec) {
        requireAdmin();
        if (spec == null) {
            throw new IllegalArgumentException("Λείπουν οι ρυθμίσεις συστήματος.");
        }
        int oldHold = config.getReservationHoldMinutes();
        int oldOpen = config.getCheckInOpenHoursBefore();
        int oldClose = config.getCheckInCloseMinutesBefore();
        int oldPassSales = config.getPassengerSalesCloseMinutes();
        int oldVehSales = config.getVehicleSalesCloseMinutes();
        int oldDelay = config.getFreeCancelDelayMinutes();
        int oldWeatherHours = config.getWeatherCancelDelayHours();
        try {
            config.setReservationHoldMinutes(spec.holdMinutes());
            config.setCheckInOpenHoursBefore(spec.checkInOpenHours());
            config.setCheckInCloseMinutesBefore(spec.checkInCloseMinutes());
            config.setPassengerSalesCloseMinutes(spec.passengerSalesCloseMinutes());
            config.setVehicleSalesCloseMinutes(spec.vehicleSalesCloseMinutes());
            config.setFreeCancelDelayMinutes(spec.freeCancelDelayMinutes());
            config.setWeatherCancelDelayHours(spec.weatherCancelDelayHours());
            saveConfig.accept(config);
        } catch (RuntimeException failure) {
            config.setReservationHoldMinutes(oldHold);
            config.setCheckInOpenHoursBefore(oldOpen);
            config.setCheckInCloseMinutesBefore(oldClose);
            config.setPassengerSalesCloseMinutes(oldPassSales);
            config.setVehicleSalesCloseMinutes(oldVehSales);
            config.setFreeCancelDelayMinutes(oldDelay);
            config.setWeatherCancelDelayHours(oldWeatherHours);
            throw failure;
        }
    }

    public synchronized void createShip(ShipSpec spec) throws BookingException {
        requireAdmin();
        Ship next = buildShip(spec);
        if (daos.getShipDAO().findById(next.getShipId()).isPresent()) {
            throw new IllegalArgumentException("Ο κωδικός πλοίου χρησιμοποιείται ήδη.");
        }
        saveShip(spec);
    }

    public synchronized void saveShip(ShipSpec spec) throws BookingException {
        requireAdmin();
        Ship next = buildShip(spec);
        Ship existing = daos.getShipDAO().findById(next.getShipId()).orElse(null);
        if (existing == null) {
            if (daos.getShipDAO().findAll().size() >= 4) {
                throw new IllegalStateException("Ο στόλος μπορεί να περιλαμβάνει έως τέσσερα πλοία.");
            }
            daos.getShipDAO().save(next.getShipId(), next);
            return;
        }
        Ship previous = buildShip(readShip(existing));
        var sailings = daos.getTripDAO().findAll().stream()
                .filter(trip -> trip.getShip().equals(existing)
                        && trip.getStatus() != TripStatus.COMPLETED
                        && trip.getStatus() != TripStatus.CANCELLED)
                .toList();
        if (next.getGettingReadyTime().compareTo(existing.getGettingReadyTime()) > 0) {
            for (int i = 0; i < sailings.size(); i++) {
                Trip a = sailings.get(i);
                for (int j = i + 1; j < sailings.size(); j++) {
                    Trip b = sailings.get(j);
                    if (TripReadiness.isConcurrentOppositePairing(a, b)) {
                        continue;       // αδελφά πλοία της ίδιας γραμμής (βλ. TripReadiness)
                    }
                    if (a.getDepartureDateTime().isBefore(b.getArrivalDateTime().plus(next.getGettingReadyTime()))
                            && b.getDepartureDateTime().isBefore(a.getArrivalDateTime().plus(next.getGettingReadyTime()))) {
                        throw new IllegalStateException(
                                "Ο αυξημένος χρόνος προετοιμασίας προκαλεί επικάλυψη στα δρομολόγια του πλοίου.");
                    }
                }
            }
        }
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
            trip.refreshCheckIn(config);
            if (trip.getStatus() != TripStatus.SCHEDULED
                    || !SystemClock.getInstance().now().isBefore(trip.getDepartureDateTime())) {
                throw new IllegalStateException("Αλλαγή πλοίου επιτρέπεται μόνο πριν ανοίξει το check-in.");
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
        if (spec == null || spec.route() == null || spec.type() == null
                || spec.category() == null || spec.season() == null) {
            throw new IllegalArgumentException("Συμπλήρωσε όλα τα υποχρεωτικά πεδία του ναύλου.");
        }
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
        if (spec == null || spec.route() == null || spec.type() == null
                || spec.category() == null || spec.season() == null) {
            throw new IllegalArgumentException("Συμπλήρωσε όλα τα υποχρεωτικά πεδία του ναύλου.");
        }
        Route route = route(spec.route());
        if (route.getRouteTariffs().size() <= 1) {
            throw new IllegalStateException("Η γραμμή πρέπει να διατηρεί τουλάχιστον έναν ναύλο.");
        }
        boolean inUse = daos.getTripDAO().findAll().stream()
                .filter(trip -> trip.getRoute().equals(route)
                        && trip.getStatus() != TripStatus.COMPLETED
                        && trip.getStatus() != TripStatus.CANCELLED
                        && TariffPricingService.seasonOf(trip.getOriginalDepartureDateTime().toLocalDate()) == spec.season())
                .anyMatch(trip -> hasCategoryCapacity(trip.getShip(), spec));
        if (inUse) {
            throw new IllegalStateException("Ο ναύλος χρησιμοποιείται από προγραμματισμένα δρομολόγια αυτής της εποχής.");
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

    private static boolean hasCategoryCapacity(Ship ship, TariffSpec spec) {
        if (spec.type() == TariffCategoryType.SEAT) {
            SeatCategory seat = SeatCategory.valueOf(spec.category());
            return ship.getSeatCapacities().stream()
                    .anyMatch(c -> c.getSeatCategory() == seat && c.getTotalSeats() > 0);
        }
        VehicleCategory vehicle = VehicleCategory.valueOf(spec.category());
        return ship.getVehicleCapacities().stream()
                .anyMatch(c -> c.getVehicleCategory() == vehicle && c.getTotalSpots() > 0);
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
        if (spec == null || spec.id() == null || spec.id().isBlank()
                || spec.name() == null || spec.name().isBlank()) {
            throw new IllegalArgumentException("Συμπλήρωσε κωδικό και όνομα πλοίου.");
        }
        String cleanId = spec.id().strip();
        String cleanName = spec.name().strip();
        if (spec.readyMinutes() < 0 || spec.seats().values().stream().anyMatch(value -> value < 0)
                || spec.vehicles().values().stream().anyMatch(value -> value < 0)
                || spec.seats().values().stream().noneMatch(value -> value > 0)) {
            throw new IllegalArgumentException("Το πλοίο χρειάζεται θετική χωρητικότητα επιβατών και έγκυρους αριθμούς.");
        }
        var ship = new Ship(cleanId, cleanName, Duration.ofMinutes(spec.readyMinutes()));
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
