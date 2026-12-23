package gr.tuc.tuclines.controller;

import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.service.PortOperationsService;
import gr.tuc.tuclines.view.PortOperationsPanel;

public final class PortOperationsController {
    private final PortOperationsPanel view;
    private final PortOperationsService operations;
    private SwingWorker<String, Void> activeWorker;
    private long revision;

    public PortOperationsController(PortOperationsPanel view, PortOperationsService operations) {
        this.view = view;
        this.operations = operations;
        view.onCheckIn(input -> run(() -> {
            String needs = operations.checkIn(input.booking(), input.ticket(), input.document(), input.proof());
            return "Το check-in καταχωρίστηκε." + (needs.isBlank() ? "" : " Ειδικές ανάγκες: " + needs);
        }));
        view.onExit(input -> run(() -> operations.temporaryExit(input.booking(), input.ticket()),
                "Η προσωρινή έξοδος καταχωρίστηκε."));
        view.onReenter(input -> run(() -> operations.reenter(input.booking(), input.ticket(), input.document()),
                "Η επανείσοδος καταχωρίστηκε."));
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
        run(() -> {
            task.run();
            return success;
        });
    }

    /** Εκτελεί την ενέργεια εκτός EDT και δείχνει το μήνυμα που επιστρέφει. */
    private void run(Supplier<String> task) {
        if (activeWorker != null) {
            return;
        }
        long requestRevision = revision;
        view.setBusy(true);
        SwingWorker<String, Void> worker = new SwingWorker<>() {
            @Override
            protected String doInBackground() {
                return task.get();
            }

            @Override
            protected void done() {
                if (revision != requestRevision || activeWorker != this) {
                    return;
                }
                activeWorker = null;
                view.setBusy(false);
                try {
                    view.showResult(get());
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
