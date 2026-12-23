package gr.tuc.tuclines.controller;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.AccountException;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.AccountService.Profile;
import gr.tuc.tuclines.interfaces.AccountService.ProfileUpdate;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.view.ProfilePanel;

/** Συνδέει την οθόνη προφίλ με το {@link AccountService}. */
public final class ProfileController {

    private final ProfilePanel view;
    private final AccountService accounts;

    private SwingWorker<?, ?> activeWorker;
    private boolean mutating;
    private boolean closed;
    private boolean refreshPending;
    private Runnable pendingLeave;

    public ProfileController(ProfilePanel view, AccountService accounts) {
        this.view = Objects.requireNonNull(view, "view");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
    }

    public void open() {
        closed = false;
        pendingLeave = null;
        view.clear();
        if (activeWorker != null) {
            refreshPending = true;
            view.setBusy(true);
            view.showLoading("Φόρτωση προφίλ…");
            return;
        }
        refresh();
    }

    public void refresh() {
        if (activeWorker != null) {
            return;
        }
        refreshPending = false;
        runTask(false, "Φόρτωση προφίλ…", accounts::profile, null, "Αποτυχία φόρτωσης προφίλ.");
    }

    public void close() {
        closed = true;
        refreshPending = false;
        pendingLeave = null;
        if (activeWorker != null && !mutating) {
            activeWorker.cancel(true);
            activeWorker = null;
            view.setBusy(false);
        }
        view.clear();
    }

    public boolean isMutating() {
        return mutating && activeWorker != null;
    }

    public void requestLeave(Runnable next) {
        if (next == null) {
            return;
        }
        if (isMutating()) {
            pendingLeave = next;
            view.showLoading("Ολοκλήρωση ενέργειας…");
            return;
        }
        next.run();
    }

    public void updateProfile(ProfileUpdate update) {
        if (activeWorker != null || update == null) {
            return;
        }
        var cleanUpdate = new ProfileUpdate(
                safeStrip(update.fullName()),
                safeStrip(update.email()),
                safeStrip(update.phone()),
                safeStrip(update.billingDetails()),
                update.notificationChannel());
        runTask(true, "Αποθήκευση προφίλ…", () -> accounts.updateProfile(cleanUpdate),
                "Το προφίλ ενημερώθηκε.", "Αποτυχία αποθήκευσης προφίλ.");
    }

    public void changePassword(String current, String next, String confirmation) {
        if (activeWorker != null) {
            return;
        }
        if (!Objects.equals(next, confirmation)) {
            view.showError("Ο νέος κωδικός και η επιβεβαίωσή του δεν ταιριάζουν.");
            return;
        }
        runTask(true, "Αλλαγή κωδικού…", () -> accounts.changePassword(current, next),
                "Ο κωδικός άλλαξε.", "Αποτυχία αλλαγής κωδικού.", view::clearPasswords);
    }

    public void savePaymentMethod(PaymentMethodType type, String details, boolean makeDefault) {
        if (activeWorker != null) {
            return;
        }
        String cleanDetails = safeStrip(details);
        runTask(true, "Αποθήκευση μεθόδου πληρωμής…",
                () -> accounts.savePaymentMethod(type, cleanDetails, makeDefault),
                "Η μέθοδος πληρωμής αποθηκεύτηκε.", "Αποτυχία αποθήκευσης μεθόδου πληρωμής.");
    }

    public void removePaymentMethod(PaymentMethodType type) {
        if (activeWorker != null || type == null) {
            return;
        }
        runTask(true, "Αφαίρεση μεθόδου πληρωμής…",
                () -> accounts.removePaymentMethod(type),
                "Η μέθοδος πληρωμής αφαιρέθηκε.", "Αποτυχία αφαίρεσης μεθόδου πληρωμής.");
    }

    private void runTask(boolean isMutation, String loadingMessage, Callable<Profile> work,
            String successMessage, String fallbackError) {
        runTask(isMutation, loadingMessage, work, successMessage, fallbackError, () -> { });
    }

    private void runTask(boolean isMutation, String loadingMessage, Callable<Profile> work,
            String successMessage, String fallbackError, Runnable onSuccess) {
        mutating = isMutation;
        view.setBusy(true);
        view.showLoading(loadingMessage);
        SwingWorker<Profile, Void> worker = new SwingWorker<>() {
            @Override
            protected Profile doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                    mutating = false;
                    view.setBusy(false);
                }
                if (closed || isCancelled()) {
                    if (refreshPending && !closed && activeWorker == null) {
                        refreshPending = false;
                        refresh();
                    }
                    return;
                }
                try {
                    Profile profile = get();
                    if (refreshPending) {
                        refreshPending = false;
                        refresh();
                        return;
                    }
                    view.showProfile(profile);
                    onSuccess.run();
                    if (successMessage != null) {
                        view.showSuccess(successMessage);
                    } else {
                        view.showLoading(" ");
                    }
                } catch (ExecutionException failure) {
                    refreshPending = false;
                    Throwable cause = failure.getCause();
                    if (cause instanceof AccountException ae) {
                        view.showError(ae.getMessage());
                    } else {
                        view.showError(fallbackError);
                    }
                } catch (InterruptedException interrupted) {
                    refreshPending = false;
                    Thread.currentThread().interrupt();
                }
                if (pendingLeave != null) {
                    Runnable next = pendingLeave;
                    pendingLeave = null;
                    next.run();
                }
            }
        };
        activeWorker = worker;
        worker.execute();
    }

    private static String safeStrip(String value) {
        return value == null ? "" : value.strip();
    }
}
