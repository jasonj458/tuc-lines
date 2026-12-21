package gr.tuc.tuclines.controller;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.NotificationQueryService;
import gr.tuc.tuclines.interfaces.NotificationQueryService.NotificationView;
import gr.tuc.tuclines.view.NotificationsPanel;

/** Συνδέει το ιστορικό ειδοποιήσεων με το {@link NotificationQueryService}. */
public final class NotificationsController {

    private final NotificationsPanel view;
    private final NotificationQueryService notifications;

    private SwingWorker<?, ?> activeWorker;
    private boolean closed;
    private long revision;

    public NotificationsController(NotificationsPanel view, NotificationQueryService notifications) {
        this.view = Objects.requireNonNull(view, "view");
        this.notifications = Objects.requireNonNull(notifications, "notifications");
    }

    public void open() {
        closed = false;
        revision++;
        view.clear();
        refresh();
    }

    public void refresh() {
        if (activeWorker != null) {
            return;
        }
        long requestRevision = revision;
        view.setBusy(true);
        view.showLoading("Ανάκτηση ειδοποιήσεων…");
        SwingWorker<List<NotificationView>, Void> worker = new SwingWorker<>() {
            @Override
            protected List<NotificationView> doInBackground() {
                return notifications.myNotifications();
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                }
                if (closed || isCancelled() || revision != requestRevision) {
                    return;
                }
                view.setBusy(false);
                try {
                    view.showNotifications(get());
                } catch (ExecutionException failure) {
                    Throwable cause = failure.getCause();
                    String detail = cause == null || cause.getMessage() == null
                            ? "Άγνωστο σφάλμα."
                            : cause.getMessage();
                    view.showError("Αποτυχία ανάκτησης ειδοποιήσεων: " + detail);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    public void close() {
        closed = true;
        revision++;
        if (activeWorker != null) {
            activeWorker.cancel(true);
            activeWorker = null;
        }
        view.setBusy(false);
        view.clear();
    }
}
