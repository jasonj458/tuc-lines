package gr.tuc.tuclines.controller;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.model.operations.PendingServiceCall;
import gr.tuc.tuclines.service.PendingCallService;
import gr.tuc.tuclines.service.ReportingService;
import gr.tuc.tuclines.service.TripCancellationService;
import gr.tuc.tuclines.service.ReportingService.ReportBundle;
import gr.tuc.tuclines.service.ReportingService.Filter;
import gr.tuc.tuclines.view.AdminOperationsPanel;

/** Συνδέει την οθόνη αναφορών και εκκρεμών κλήσεων με τις υπηρεσίες διοίκησης. */
public final class AdminOperationsController {

    private record Data(ReportBundle reports, List<PendingServiceCall> calls, String message) { }

    private final AdminOperationsPanel view;
    private final ReportingService reporting;
    private final PendingCallService pendingCalls;
    private SwingWorker<Data, Void> activeWorker;
    private long revision;

    public AdminOperationsController(AdminOperationsPanel view, ReportingService reporting,
            PendingCallService pendingCalls) {
        this(view, reporting, pendingCalls, null, null);
    }

    public AdminOperationsController(AdminOperationsPanel view, ReportingService reporting,
            PendingCallService pendingCalls, Consumer<String> approveDeparture,
            TripCancellationService cancellations) {
        this.view = Objects.requireNonNull(view, "view");
        this.reporting = Objects.requireNonNull(reporting, "reporting");
        this.pendingCalls = Objects.requireNonNull(pendingCalls, "pendingCalls");

        view.onRefresh(this::open);
        if (approveDeparture != null) {
            view.onApproveDeparture(code -> run(() -> {
                approveDeparture.accept(code);
                return "Η αναχώρηση εγκρίθηκε.";
            }));
        }
        if (cancellations != null) {
            view.onCancelTrip((code, reason) -> run(() -> cancellations.cancel(code, reason)));
        }
        view.onExport(export -> run(() -> {
            reporting.export(export.path(), export.rows(), export.replace());
            return "Η αναφορά εξήχθη.";
        }));
        view.onRetryCall(id -> run(() -> pendingCalls.retryCall(id)));
        view.onResolveCall(id -> run(() -> {
            pendingCalls.markResolved(id);
            return "Η κλήση " + id + " σημειώθηκε ως διεκπεραιωμένη.";
        }));
        view.onRetryNotifications(() -> run(() -> {
            int sent = pendingCalls.retryFailedNotifications();
            return "Απεστάλησαν εκ νέου " + sent + " ειδοποιήσεις.";
        }));
    }

    public void open() {
        run(() -> " ");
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

    private void run(Callable<String> action) {
        if (activeWorker != null) {
            return;
        }
        Filter filter;
        try {
            filter = view.filter();
        } catch (IllegalArgumentException invalid) {
            view.showStatus(invalid.getMessage());
            return;
        }
        long reqRev = revision;
        view.setBusy(true);
        SwingWorker<Data, Void> worker = new SwingWorker<>() {
            @Override
            protected Data doInBackground() throws Exception {
                String msg = action.call();
                return new Data(reporting.generate(filter), pendingCalls.listCalls(), msg);
            }

            @Override
            protected void done() {
                if (revision != reqRev || activeWorker != this) {
                    return;
                }
                activeWorker = null;
                view.setBusy(false);
                try {
                    Data data = get();
                    view.showData(data.reports(), data.calls());
                    if (data.message() != null && !data.message().isBlank()) {
                        view.showStatus(data.message());
                    }
                } catch (ExecutionException failed) {
                    Throwable cause = failed.getCause();
                    view.showStatus(cause == null || cause.getMessage() == null || cause.getMessage().isBlank()
                            ? "Η ενέργεια απέτυχε." : cause.getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }
}
