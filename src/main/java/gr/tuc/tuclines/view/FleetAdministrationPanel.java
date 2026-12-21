package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.*;

import gr.tuc.tuclines.model.network.*;
import gr.tuc.tuclines.service.FleetAdministrationService.ConfigSpec;
import gr.tuc.tuclines.service.FleetAdministrationService.Overview;
import gr.tuc.tuclines.service.FleetAdministrationService.PortSpec;
import gr.tuc.tuclines.service.FleetAdministrationService.ShipSpec;
import gr.tuc.tuclines.service.FleetAdministrationService.TariffSpec;
import gr.tuc.tuclines.service.FleetAdministrationService.TripSpec;

/** Φόρμες στόλου, ανάθεσης πλοίου και ναύλων. */
public final class FleetAdministrationPanel extends JPanel {
    private final JComboBox<ShipSpec> ships = new JComboBox<>();
    private final JTextField shipId = field("fleetShipId");
    private final JTextField shipName = field("fleetShipName");
    private final JTextField ready = field("fleetReady");
    private final EnumMap<SeatCategory, JTextField> seats = new EnumMap<>(SeatCategory.class);
    private final EnumMap<VehicleCategory, JTextField> vehicles = new EnumMap<>(VehicleCategory.class);
    private final JComboBox<TripSpec> trips = new JComboBox<>();
    private final JComboBox<ShipSpec> assignmentShip = new JComboBox<>();
    private final JComboBox<String> routes = new JComboBox<>();
    private final JComboBox<TariffSpec> tariffs = new JComboBox<>();
    private final JComboBox<TariffCategoryType> type = new JComboBox<>(TariffCategoryType.values());
    private final JComboBox<String> category = new JComboBox<>();
    private final JComboBox<Season> season = new JComboBox<>(Season.values());
    private final JTextField fare = field("tariffFare");
    private final JTextField discount = field("tariffDiscount");
    private final JButton saveShip = button("Αποθήκευση πλοίου", "fleetSaveShip");
    private final JButton deleteShip = button("Διαγραφή πλοίου", "fleetDeleteShip");
    private final JButton newShip = button("Νέο πλοίο", "fleetNewShip");
    private final JButton assign = button("Ανάθεση πλοίου", "fleetAssignShip");
    private final JButton saveTariff = button("Αποθήκευση ναύλου", "tariffSave");
    private final JButton newTariff = button("Νέος ναύλος", "tariffNew");
    private final JButton deleteTariff = button("Διαγραφή ναύλου", "tariffDelete");
    private final JComboBox<PortSpec> portCombo = new JComboBox<>();
    private final JTextField portFeeField = field("adminPortFee");
    private final JButton savePortFee = button("Αποθήκευση τέλους", "adminSavePortFee");
    private final JTextField holdMinutesField = field("configHoldMinutes");
    private final JTextField checkInOpenField = field("configCheckInOpenHours");
    private final JTextField checkInCloseField = field("configCheckInCloseMinutes");
    private final JTextField passengerSalesField = field("configPassengerSalesClose");
    private final JTextField vehicleSalesField = field("configVehicleSalesClose");
    private final JTextField freeCancelDelayField = field("configFreeCancelDelay");
    private final JTextField weatherCancelDelayField = field("configWeatherCancelDelay");
    private final JButton saveConfig = button("Αποθήκευση ρυθμίσεων", "adminSaveConfig");
    private final JLabel status = new JLabel(" ");
    private final JTabbedPane tabs = new JTabbedPane();
    private List<TariffSpec> allTariffs = List.of();
    private boolean busy;

    public FleetAdministrationPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        setName("fleetAdministrationPanel");
        status.setName("fleetStatus");
        ships.setName("fleetShips");
        ships.setRenderer(renderer(ship -> ship.id() + " · " + ship.name()));
        assignmentShip.setName("fleetAssignmentShip");
        assignmentShip.setRenderer(renderer(ship -> ship.id() + " · " + ship.name()));
        trips.setName("fleetTrips");
        trips.setRenderer(renderer(trip -> trip.code() + " · " + trip.ship() + " · " + formatDeparture(trip.departure())));
        routes.setName("tariffRoute");
        tariffs.setName("tariffEntries");
        tariffs.setRenderer(renderer(tariff -> seasonLabel(tariff.season()) + " · "
                + typeLabel(tariff.type()) + " · " + categoryLabel(tariff.type(), tariff.category())));
        type.setName("tariffType");
        type.setRenderer(renderer(FleetAdministrationPanel::typeLabel));
        category.setName("tariffCategory");
        category.setRenderer(renderer(code -> categoryLabel((TariffCategoryType) type.getSelectedItem(), code)));
        season.setName("tariffSeason");
        season.setRenderer(renderer(FleetAdministrationPanel::seasonLabel));
        shipId.setToolTipText("Για νέο πλοίο πάτησε «Νέο πλοίο».");
        type.setToolTipText("Για νέο συνδυασμό ναύλου πάτησε «Νέος ναύλος».");
        category.setToolTipText("Για νέο συνδυασμό ναύλου πάτησε «Νέος ναύλος».");
        season.setToolTipText("Για νέο συνδυασμό ναύλου πάτησε «Νέος ναύλος».");
        tabs.setName("fleetTabs");
        tabs.addTab("Στόλος", buildFleet());
        tabs.addTab("Ανάθεση πλοίου", buildAssignment());
        tabs.addTab("Τιμοκατάλογοι", buildTariffs());
        tabs.addTab("Λιμάνια & Ρυθμίσεις", buildSettings());
        add(tabs, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        portCombo.setName("adminPorts");
        portCombo.setRenderer(renderer(port -> port.code() + " · " + port.name()));
        portCombo.addActionListener(event -> showPort((PortSpec) portCombo.getSelectedItem()));
        ships.addActionListener(event -> showShip((ShipSpec) ships.getSelectedItem()));
        newShip.addActionListener(event -> {
            ships.setSelectedItem(null);
            showShip(null);
            shipId.requestFocusInWindow();
        });
        routes.addActionListener(event -> showRouteTariffs());
        tariffs.addActionListener(event -> showTariff((TariffSpec) tariffs.getSelectedItem()));
        newTariff.addActionListener(event -> {
            tariffs.setSelectedItem(null);
            showTariff(null);
        });
        type.addActionListener(event -> showCategories());
        showCategories();
        updateShipControls();
        updateAssignmentControls();
    }

    private JPanel buildFleet() {
        var fields = form();
        addField(fields, "Αποθηκευμένα πλοία", ships);
        addField(fields, "Κωδικός", shipId);
        addField(fields, "Όνομα", shipName);
        addField(fields, "Χρόνος προετοιμασίας (λεπτά)", ready);
        for (SeatCategory seat : SeatCategory.values()) {
            var input = field("fleetSeats" + seat.name());
            seats.put(seat, input);
            addField(fields, UiTheme.seatCategoryLabel(seat), input);
        }
        for (VehicleCategory vehicle : VehicleCategory.values()) {
            var input = field("fleetVehicles" + vehicle.name());
            vehicles.put(vehicle, input);
            addField(fields, UiTheme.vehicleCategoryLabel(vehicle), input);
        }
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        var scroll = new JScrollPane(fields);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        panel.add(scroll, BorderLayout.CENTER);
        var actions = new JPanel();
        actions.add(newShip);
        actions.add(saveShip);
        actions.add(deleteShip);
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildAssignment() {
        var fields = form();
        addField(fields, "Δρομολόγιο", trips);
        addField(fields, "Νέο πλοίο", assignmentShip);
        return layout(fields, assign);
    }

    private JPanel buildTariffs() {
        var fields = form();
        addField(fields, "Γραμμή", routes);
        addField(fields, "Αποθηκευμένοι ναύλοι", tariffs);
        addField(fields, "Τύπος", type);
        addField(fields, "Κατηγορία", category);
        addField(fields, "Εποχή", season);
        addField(fields, "Καθαρός ναύλος (€)", fare);
        addField(fields, "Έκπτωση κατοίκου (%)", discount);
        return layout(fields, newTariff, saveTariff, deleteTariff);
    }

    private JPanel buildSettings() {
        var fields = form();
        addField(fields, "Λιμάνι", portCombo);
        addField(fields, "Λιμενικό τέλος (€)", portFeeField);
        addField(fields, "Διάρκεια δέσμευσης (λεπτά)", holdMinutesField);
        addField(fields, "Άνοιγμα check-in (ώρες πριν)", checkInOpenField);
        addField(fields, "Κλείσιμο check-in (λεπτά πριν)", checkInCloseField);
        addField(fields, "Κλείσιμο πωλήσεων επιβατών (λεπτά πριν)", passengerSalesField);
        addField(fields, "Κλείσιμο πωλήσεων οχημάτων (λεπτά πριν)", vehicleSalesField);
        addField(fields, "Όριο καθυστέρησης 100% επιστροφής (λεπτά)", freeCancelDelayField);
        addField(fields, "Όριο καθυστέρησης καιρού πριν την αυτόματη ακύρωση (ώρες)", weatherCancelDelayField);
        return layout(fields, savePortFee, saveConfig);
    }

    public void onSaveShip(BiConsumer<ShipSpec, Boolean> action) {
        saveShip.addActionListener(event -> {
            try {
                var seatCounts = new EnumMap<SeatCategory, Integer>(SeatCategory.class);
                var vehicleCounts = new EnumMap<VehicleCategory, Integer>(VehicleCategory.class);
                seats.forEach((key, field) -> seatCounts.put(key, integer(field)));
                vehicles.forEach((key, field) -> vehicleCounts.put(key, integer(field)));
                action.accept(new ShipSpec(shipId.getText().strip(), shipName.getText().strip(), integer(ready),
                        seatCounts, vehicleCounts), ships.getSelectedItem() == null);
            } catch (NumberFormatException invalid) {
                showStatus("Οι χωρητικότητες και τα λεπτά πρέπει να είναι ακέραιοι αριθμοί.");
            }
        });
    }

    public void onDeleteShip(Consumer<String> action) {
        deleteShip.addActionListener(event -> {
            if (ships.getSelectedItem() instanceof ShipSpec ship
                    && JOptionPane.showConfirmDialog(this, "Διαγραφή του πλοίου " + ship.name() + ";",
                            "Διαγραφή πλοίου", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                action.accept(ship.id());
            }
        });
    }

    public void onAssign(BiConsumer<String, String> action) {
        assign.addActionListener(event -> {
            if (trips.getSelectedItem() instanceof TripSpec trip && assignmentShip.getSelectedItem() instanceof ShipSpec ship) {
                action.accept(trip.code(), ship.id());
            }
        });
    }

    public void onSaveTariff(BiConsumer<TariffSpec, Boolean> action) {
        saveTariff.addActionListener(event -> {
            try {
                if (routes.getSelectedItem() instanceof String route && category.getSelectedItem() instanceof String code) {
                    action.accept(new TariffSpec(route, (TariffCategoryType) type.getSelectedItem(), code,
                            (Season) season.getSelectedItem(), decimal(fare), decimal(discount)),
                            tariffs.getSelectedItem() == null);
                } else {
                    showStatus("Επίλεξε γραμμή και κατηγορία πριν την αποθήκευση.");
                }
            } catch (NumberFormatException invalid) {
                showStatus("Συμπλήρωσε έγκυρο ναύλο και προαιρετικό ποσοστό έκπτωσης.");
            }
        });
    }

    public void onDeleteTariff(Consumer<TariffSpec> action) {
        deleteTariff.addActionListener(event -> {
            if (tariffs.getSelectedItem() instanceof TariffSpec tariff
                    && JOptionPane.showConfirmDialog(this, "Να διαγραφεί ο επιλεγμένος ναύλος;",
                            "Διαγραφή ναύλου", JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
                action.accept(tariff);
            }
        });
    }

    public void onSavePortFee(BiConsumer<String, BigDecimal> action) {
        savePortFee.addActionListener(event -> {
            try {
                if (portCombo.getSelectedItem() instanceof PortSpec port) {
                    BigDecimal fee = decimal(portFeeField);
                    if (fee == null) {
                        showStatus("Συμπλήρωσε έγκυρο λιμενικό τέλος.");
                        return;
                    }
                    action.accept(port.code(), fee);
                }
            } catch (NumberFormatException invalid) {
                showStatus("Το λιμενικό τέλος πρέπει να είναι έγκυρος αριθμός.");
            }
        });
    }

    public void onSaveConfig(Consumer<ConfigSpec> action) {
        saveConfig.addActionListener(event -> {
            try {
                action.accept(new ConfigSpec(integer(holdMinutesField), integer(checkInOpenField),
                        integer(checkInCloseField), integer(passengerSalesField),
                        integer(vehicleSalesField), integer(freeCancelDelayField),
                        integer(weatherCancelDelayField)));
            } catch (NumberFormatException invalid) {
                showStatus("Οι παράμετροι συστήματος πρέπει να είναι ακέραιοι αριθμοί.");
            }
        });
    }

    public void showOverview(Overview data) {
        String oldRoute = (String) routes.getSelectedItem();
        ShipSpec oldShip = (ShipSpec) ships.getSelectedItem();
        TripSpec oldTrip = (TripSpec) trips.getSelectedItem();
        TariffSpec oldTariff = (TariffSpec) tariffs.getSelectedItem();
        ships.setModel(new DefaultComboBoxModel<>(data.ships().toArray(ShipSpec[]::new)));
        assignmentShip.setModel(new DefaultComboBoxModel<>(data.ships().toArray(ShipSpec[]::new)));
        trips.setModel(new DefaultComboBoxModel<>(data.trips().toArray(TripSpec[]::new)));
        allTariffs = data.tariffs();
        routes.setModel(new DefaultComboBoxModel<>(data.routes().toArray(String[]::new)));
        if (oldRoute != null && data.routes().contains(oldRoute)) {
            routes.setSelectedItem(oldRoute);
        }
        showShip((ShipSpec) ships.getSelectedItem());
        showRouteTariffs();
        if (oldShip != null) {
            data.ships().stream().filter(ship -> ship.id().equals(oldShip.id())).findFirst()
                    .ifPresent(ships::setSelectedItem);
        }
        if (oldTrip != null) {
            data.trips().stream().filter(trip -> trip.code().equals(oldTrip.code())).findFirst()
                    .ifPresent(trips::setSelectedItem);
        }
        if (oldTariff != null) {
            allTariffs.stream().filter(tariff -> tariff.route().equals(oldTariff.route())
                    && tariff.type() == oldTariff.type() && tariff.category().equals(oldTariff.category())
                    && tariff.season() == oldTariff.season()).findFirst().ifPresent(tariffs::setSelectedItem);
        }
        PortSpec oldPort = (PortSpec) portCombo.getSelectedItem();
        portCombo.setModel(new DefaultComboBoxModel<>(data.ports().toArray(PortSpec[]::new)));
        if (oldPort != null) {
            data.ports().stream().filter(port -> port.code().equals(oldPort.code())).findFirst()
                    .ifPresent(portCombo::setSelectedItem);
        }
        showPort((PortSpec) portCombo.getSelectedItem());
        if (data.config() != null) {
            holdMinutesField.setText(Integer.toString(data.config().holdMinutes()));
            checkInOpenField.setText(Integer.toString(data.config().checkInOpenHours()));
            checkInCloseField.setText(Integer.toString(data.config().checkInCloseMinutes()));
            passengerSalesField.setText(Integer.toString(data.config().passengerSalesCloseMinutes()));
            vehicleSalesField.setText(Integer.toString(data.config().vehicleSalesCloseMinutes()));
            freeCancelDelayField.setText(Integer.toString(data.config().freeCancelDelayMinutes()));
            weatherCancelDelayField.setText(Integer.toString(data.config().weatherCancelDelayHours()));
        }
        updateShipControls();
        updateAssignmentControls();
        updateTariffControls();
    }

    private void showPort(PortSpec port) {
        portFeeField.setText(port == null || port.portFee() == null ? "" : port.portFee().toPlainString());
        savePortFee.setEnabled(!busy && port != null);
    }

    public void setBusy(boolean busy) {
        this.busy = busy;
        for (var button : List.of(saveShip, newShip, saveTariff, newTariff, saveConfig)) {
            button.setEnabled(!busy);
        }
        for (var combo : List.<JComboBox<?>>of(ships, assignmentShip, trips, routes, tariffs, portCombo)) {
            combo.setEnabled(!busy);
        }
        shipId.setEnabled(!busy);
        shipName.setEnabled(!busy);
        ready.setEnabled(!busy);
        seats.values().forEach(field -> field.setEnabled(!busy));
        vehicles.values().forEach(field -> field.setEnabled(!busy));
        fare.setEnabled(!busy);
        discount.setEnabled(!busy);
        portFeeField.setEnabled(!busy);
        holdMinutesField.setEnabled(!busy);
        checkInOpenField.setEnabled(!busy);
        checkInCloseField.setEnabled(!busy);
        passengerSalesField.setEnabled(!busy);
        vehicleSalesField.setEnabled(!busy);
        freeCancelDelayField.setEnabled(!busy);
        weatherCancelDelayField.setEnabled(!busy);
        savePortFee.setEnabled(!busy && portCombo.getSelectedItem() != null);
        updateShipControls();
        updateAssignmentControls();
        updateTariffControls();
    }

    public void showStatus(String message) {
        status.setText(message);
    }

    private void showShip(ShipSpec ship) {
        shipId.setEditable(ship == null);
        shipId.setText(ship == null ? "" : ship.id());
        shipName.setText(ship == null ? "" : ship.name());
        ready.setText(ship == null ? "0" : Integer.toString(ship.readyMinutes()));
        seats.forEach((key, input) -> input.setText(ship == null ? "0" : Integer.toString(ship.seats().getOrDefault(key, 0))));
        vehicles.forEach((key, input) -> input.setText(ship == null ? "0" : Integer.toString(ship.vehicles().getOrDefault(key, 0))));
        updateShipControls();
    }

    private void updateShipControls() {
        deleteShip.setEnabled(!busy && ships.getSelectedItem() != null);
    }

    private void updateAssignmentControls() {
        assign.setEnabled(!busy && trips.getSelectedItem() != null && assignmentShip.getSelectedItem() != null);
    }

    private void showRouteTariffs() {
        var matches = allTariffs.stream().filter(tariff -> tariff.route().equals(routes.getSelectedItem())).toList();
        tariffs.setModel(new DefaultComboBoxModel<>(matches.toArray(TariffSpec[]::new)));
        showTariff((TariffSpec) tariffs.getSelectedItem());
    }

    private void showTariff(TariffSpec tariff) {
        if (tariff == null) {
            type.setSelectedItem(TariffCategoryType.SEAT);
            category.setSelectedIndex(0);
            season.setSelectedIndex(0);
            fare.setText("");
            discount.setText("");
        } else {
            type.setSelectedItem(tariff.type());
            category.setSelectedItem(tariff.category());
            season.setSelectedItem(tariff.season());
            fare.setText(tariff.fare().toPlainString());
            discount.setText(tariff.residentDiscount() == null ? "" : tariff.residentDiscount().toPlainString());
        }
        updateTariffControls();
    }

    private void updateTariffControls() {
        boolean creating = tariffs.getSelectedItem() == null;
        type.setEnabled(!busy && creating);
        category.setEnabled(!busy && creating);
        season.setEnabled(!busy && creating);
        deleteTariff.setEnabled(!busy && !creating);
    }

    private static String typeLabel(TariffCategoryType value) {
        return value == TariffCategoryType.SEAT ? "Θέση" : "Όχημα";
    }

    private static String seasonLabel(Season value) {
        return value == Season.HIGH ? "Υψηλή (Καλοκαίρι)" : "Χαμηλή";
    }

    private static String categoryLabel(TariffCategoryType type, String code) {
        if (code == null || code.isBlank()) {
            return "";
        }
        try {
            return type == TariffCategoryType.VEHICLE
                    ? UiTheme.vehicleCategoryLabel(VehicleCategory.valueOf(code))
                    : UiTheme.seatCategoryLabel(SeatCategory.valueOf(code));
        } catch (IllegalArgumentException unknown) {
            return code;
        }
    }

    private static String formatDeparture(String iso) {
        try {
            return DateTimeFormatter.ofPattern("dd/MM/uuuu HH:mm").format(LocalDateTime.parse(iso));
        } catch (RuntimeException ignored) {
            return iso;
        }
    }

    private void showCategories() {
        String[] entries = type.getSelectedItem() == TariffCategoryType.SEAT
                ? java.util.Arrays.stream(SeatCategory.values()).map(Enum::name).toArray(String[]::new)
                : java.util.Arrays.stream(VehicleCategory.values()).map(Enum::name).toArray(String[]::new);
        category.setModel(new DefaultComboBoxModel<>(entries));
    }

    private static BigDecimal decimal(JTextField input) {
        String text = input.getText().strip();
        return text.isEmpty() ? null : new BigDecimal(text.replace(',', '.'));
    }

    private static int integer(JTextField input) {
        return Integer.parseInt(input.getText().strip());
    }

    private static JPanel form() {
        return new JPanel(new GridLayout(0, 2, 8, 6));
    }

    private static JPanel layout(JPanel fields, JButton... buttons) {
        var panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(fields, BorderLayout.NORTH);
        var actions = new JPanel();
        for (JButton button : buttons) {
            actions.add(button);
        }
        panel.add(actions, BorderLayout.SOUTH);
        return panel;
    }

    private static void addField(JPanel fields, String label, JComponent input) {
        var text = UiTheme.hintLabel(label);
        text.setLabelFor(input);
        fields.add(text);
        fields.add(input);
    }

    private static JTextField field(String name) {
        var field = new JTextField(22);
        field.setName(name);
        return field;
    }

    private static JButton button(String label, String name) {
        var button = UiTheme.secondaryButton(label);
        button.setName(name);
        return button;
    }

    @SuppressWarnings("unchecked")
    private static <T> ListCellRenderer<T> renderer(java.util.function.Function<T, String> text) {
        var delegate = new DefaultListCellRenderer();
        return (list, value, index, selected, focused) -> delegate.getListCellRendererComponent(
                (JList<Object>) (JList<?>) list, value == null ? "" : text.apply(value), index, selected, focused);
    }
}
