package gr.tuc.tuclines.controller;

import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;
import gr.tuc.tuclines.interfaces.BookingException;
import gr.tuc.tuclines.service.FleetAdministrationService;
import gr.tuc.tuclines.service.FleetAdministrationService.Overview;
import gr.tuc.tuclines.view.FleetAdministrationPanel;

public final class FleetAdministrationController {
    private final FleetAdministrationPanel view;
    private final FleetAdministrationService service;
    private boolean running;

    public FleetAdministrationController(FleetAdministrationPanel view, FleetAdministrationService service) {
        this.view = view;
        this.service = service;
        view.onSaveShip((ship, create) -> run(() -> {
            if (create) {
                service.createShip(ship);
            } else {
                service.saveShip(ship);
            }
        }, "Το πλοίο αποθηκεύτηκε."));
        view.onDeleteShip(code -> run(() -> service.deleteShip(code), "Το πλοίο διαγράφηκε."));
        view.onAssign((trip, ship) -> run(() -> service.assignShip(trip, ship), "Η ανάθεση αποθηκεύτηκε."));
        view.onSaveTariff((tariff, create) -> run(() -> {
            if (create) {
                service.createTariff(tariff);
            } else {
                service.saveTariff(tariff);
            }
        }, "Ο ναύλος αποθηκεύτηκε."));
        view.onDeleteTariff(tariff -> run(() -> service.deleteTariff(tariff), "Ο ναύλος διαγράφηκε."));
    }

    public void open() {
        run(() -> { }, " ");
    }

    private void run(Change change, String success) {
        if (running) {
            return;
        }
        running = true;
        view.setBusy(true);
        new SwingWorker<Overview, Void>() {
            @Override
            protected Overview doInBackground() throws BookingException {
                change.run();
                return service.overview();
            }

            @Override
            protected void done() {
                running = false;
                view.setBusy(false);
                try {
                    view.showOverview(get());
                    view.showStatus(success);
                } catch (ExecutionException failed) {
                    view.showStatus(failed.getCause().getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    @FunctionalInterface
    private interface Change {
        void run() throws BookingException;
    }
}
