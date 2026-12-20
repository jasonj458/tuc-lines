package gr.tuc.tuclines;

import java.util.List;
import javax.swing.SwingUtilities;

import gr.tuc.tuclines.controller.TripSearchController;
import gr.tuc.tuclines.model.network.TripStatusEvents;
import gr.tuc.tuclines.service.stub.StubInventoryService;
import gr.tuc.tuclines.service.stub.StubTripSearchService;
import gr.tuc.tuclines.view.MainWindow;
import gr.tuc.tuclines.view.TripSearchPanel;

/** Σημείο εκκίνησης της επιτραπέζιας εφαρμογής TUC Lines. */
public final class TucLinesApp {

    private TucLinesApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            var searchPanel = new TripSearchPanel(
                    List.of("Χανιά", "Πειραιάς", "Ηράκλειο", "Σαντορίνη", "Μήλος"),
                    StubTripSearchService.DEMO_DATE);
            var search = new TripSearchController(searchPanel, new StubTripSearchService(),
                    new StubInventoryService(), new TripStatusEvents());
            searchPanel.onSearch(search::search);
            new MainWindow(searchPanel, search::open, search::close).setVisible(true);
        });
    }
}
