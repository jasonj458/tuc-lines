package gr.tuc.tuclines.view;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Component;
import java.awt.Container;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JCheckBox;
import javax.swing.JSpinner;
import java.util.concurrent.atomic.AtomicReference;
import gr.tuc.tuclines.model.network.SeatCategory;
import gr.tuc.tuclines.model.network.VehicleCategory;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import gr.tuc.tuclines.interfaces.Availability;

class TripSearchPanelTest {
    @Test
    void resultsAreClearedOnlyWhenTheSelectedPortChanges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalDate date = LocalDate.of(2026, 12, 23);
            var panel = new TripSearchPanel(List.of("Χανιά", "Πειραιάς", "Μήλος"), date);
            var results = (JTable) named(panel, "tripResults");
            var origin = (JComboBox<?>) named(panel, "originPort");
            var destination = (JComboBox<?>) named(panel, "destinationPort");

            var trips = List.of(new Availability("TL101", Map.of(), Map.of(), true));
            panel.showResults(trips, date);
            origin.setSelectedItem(origin.getSelectedItem());
            assertEquals(1, results.getRowCount());
            destination.setSelectedItem(destination.getSelectedItem());
            assertEquals(1, results.getRowCount());

            origin.setSelectedItem("Μήλος");
            assertEquals(0, results.getRowCount());
            panel.showResults(trips, date);
            destination.setSelectedItem("Χανιά");
            assertEquals(0, results.getRowCount());
        });
    }

    @Test
    void swapPortsExchangesOriginAndDestinationAndClearsResults() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalDate date = LocalDate.of(2026, 12, 23);
            var panel = new TripSearchPanel(List.of("Χανιά", "Πειραιάς", "Μήλος"), date);
            var results = (JTable) named(panel, "tripResults");
            var origin = (JComboBox<?>) named(panel, "originPort");
            var destination = (JComboBox<?>) named(panel, "destinationPort");
            var swap = (JButton) named(panel, "swapPorts");

            panel.showResults(List.of(new Availability("TL101", Map.of(), Map.of(), true)), date);
            assertEquals("Χανιά", origin.getSelectedItem());
            assertEquals("Πειραιάς", destination.getSelectedItem());

            swap.doClick(0);

            assertEquals("Πειραιάς", origin.getSelectedItem());
            assertEquals("Χανιά", destination.getSelectedItem());
            assertEquals(0, results.getRowCount());
        });
    }

    @Test
    void filtersUpdateRowsAndBookingCarriesTheSelectedSailingDate() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LocalDate day = LocalDate.of(2027, 7, 5);
            var panel = new TripSearchPanel(List.of("Χανιά", "Πειραιάς"), day);
            var table = (JTable) named(panel, "tripResults");
            var nextDay = (JCheckBox) named(panel, "includeNextDay");
            var passengers = (JSpinner) named(panel, "minPassengers");
            var vehicles = (JSpinner) named(panel, "minVehicles");
            var type = (JComboBox<?>) named(panel, "vehicleAvailabilityCategory");
            var selection = new AtomicReference<TripSearchPanel.Selection>();
            panel.onBooking(selection::set);
            panel.showSearchResults(List.of(
                    new TripSearchPanel.Result(new Availability("T1", Map.of(SeatCategory.DECK, 1),
                            Map.of(VehicleCategory.MOTORCYCLE, 1), true), day, null),
                    new TripSearchPanel.Result(new Availability("T2", Map.of(SeatCategory.DECK, 2),
                            Map.of(VehicleCategory.CAR, 1), true), day.plusDays(1), null)), day);

            assertEquals(1, table.getRowCount());
            nextDay.doClick(0);
            assertEquals(2, table.getRowCount());
            passengers.setValue(2);
            assertEquals(1, table.getRowCount());
            passengers.setValue(1);
            vehicles.setValue(1);
            type.setSelectedItem("Ι.Χ.");
            assertEquals(1, table.getRowCount());
            table.setRowSelectionInterval(0, 0);
            ((JButton) named(panel, "bookSelectedTrip")).doClick(0);
            assertEquals(new TripSearchPanel.Selection("T2", "Χανιά", "Πειραιάς", day.plusDays(1)),
                    selection.get());
            nextDay.doClick(0);
            assertEquals(0, table.getRowCount());
        });
    }

    private static Component named(Container parent, String name) {
        for (Component component : parent.getComponents()) {
            if (Objects.equals(component.getName(), name)) {
                return component;
            }
            if (component instanceof Container children) {
                Component match = named(children, name);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }
}
