package gr.tuc.tuclines.controller;

import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.view.PortOperationsPanel;

public final class PortOperationsController {
    private final PortOperationsPanel view;
    private long revision;

    public PortOperationsController(PortOperationsPanel view, PortOperationsService operations) {
        this.view = view;
        view.onCheckIn(input -> run(() -> operations.checkIn(input.booking(), input.ticket(),
                input.document(), input.proof()), "Το check-in καταχωρίστηκε."));
        view.onDepart(code -> run(() -> operations.depart(code), "Η αναχώρηση καταχωρίστηκε."));
        view.onArrive(code -> run(() -> operations.arrive(code), "Η άφιξη καταχωρίστηκε."));
    }

    public void close() {
        revision++;
        view.clear();
    }

    private void run(Runnable task, String success) {
        long requestRevision = revision;
        view.setBusy(true);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() {
                task.run();
                return null;
            }

            @Override
            protected void done() {
                view.setBusy(false);
                if (revision != requestRevision) {
                    return;
                }
                try {
                    get();
                    view.showResult(success);
                } catch (ExecutionException failed) {
                    view.showResult(failed.getCause().getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
