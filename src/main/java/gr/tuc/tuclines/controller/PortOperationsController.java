package gr.tuc.tuclines.controller;

import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.view.PortOperationsPanel;

public final class PortOperationsController {
    private final PortOperationsPanel view;
    private final PortOperationsService operations;
    private SwingWorker<Void, Void> activeWorker;
    private long revision;

    public PortOperationsController(PortOperationsPanel view, PortOperationsService operations) {
        this.view = view;
        this.operations = operations;
        view.onCheckIn(input -> run(() -> operations.checkIn(input.booking(), input.ticket(),
                input.document(), input.proof()), "Το check-in καταχωρίστηκε."));
        view.onDepart(code -> run(() -> operations.depart(code), "Η αναχώρηση καταχωρίστηκε."));
        view.onArrive(code -> run(() -> operations.arrive(code), "Η άφιξη καταχωρίστηκε."));
    }

    public void open() {
        try {
            view.setAssignedPort(operations.assignedPortCode());
            view.setBusy(false);
        } catch (RuntimeException failure) {
            view.setAssignedPort(null);
            view.setBusy(true);
            String msg = failure.getMessage() == null || failure.getMessage().isBlank()
                    ? "Αδυναμία φόρτωσης λιμανιού." : failure.getMessage();
            view.showResult(msg);
        }
    }

    public void close() {
        revision++;
        SwingWorker<?, ?> worker = activeWorker;
        activeWorker = null;
        if (worker != null) {
            worker.cancel(true);
        }
        view.setBusy(false);
        view.clear();
    }

    private void run(Runnable task, String success) {
        if (activeWorker != null) {
            return;
        }
        long requestRevision = revision;
        view.setBusy(true);
        SwingWorker<Void, Void> worker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() {
                task.run();
                return null;
            }

            @Override
            protected void done() {
                if (revision != requestRevision || activeWorker != this) {
                    return;
                }
                activeWorker = null;
                view.setBusy(false);
                try {
                    get();
                    view.showResult(success);
                } catch (ExecutionException failed) {
                    Throwable cause = failed.getCause();
                    String msg = cause == null || cause.getMessage() == null || cause.getMessage().isBlank()
                            ? "Η ενέργεια απέτυχε." : cause.getMessage();
                    view.showResult(msg);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }
}
