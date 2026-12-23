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
    private SwingWorker<Overview, Void> activeWorker;
    private long revision;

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
        view.onSavePortFee((code, fee) -> run(() -> service.updatePortFee(code, fee),
                "Το λιμενικό τέλος αποθηκεύτηκε."));
        view.onSaveConfig(cfg -> run(() -> service.updateSystemConfig(cfg),
                "Οι ρυθμίσεις συστήματος αποθηκεύτηκαν."));
    }

    public void open() {
        run(() -> { }, " ");
    }

    public void close() {
        revision++;
        SwingWorker<?, ?> worker = activeWorker;
        activeWorker = null;
        if (worker != null) {
            worker.cancel(true);
        }
        view.setBusy(false);
        view.showStatus(" ");
    }

    private void run(Change change, String success) {
        if (activeWorker != null) {
            return;
        }
        long requestRevision = revision;
        view.setBusy(true);
        SwingWorker<Overview, Void> worker = new SwingWorker<>() {
            @Override
            protected Overview doInBackground() throws BookingException {
                change.run();
                return service.overview();
            }

            @Override
            protected void done() {
                if (revision != requestRevision || activeWorker != this) {
                    return;
                }
                activeWorker = null;
                view.setBusy(false);
                try {
                    view.showOverview(get());
                    view.showStatus(success);
                } catch (ExecutionException failed) {
                    Throwable cause = failed.getCause();
                    String msg = cause == null || cause.getMessage() == null || cause.getMessage().isBlank()
                            ? "Η ενέργεια απέτυχε." : cause.getMessage();
                    view.showStatus(msg);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    @FunctionalInterface
    private interface Change {
        void run() throws BookingException;
    }
}
