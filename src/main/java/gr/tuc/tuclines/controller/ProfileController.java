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

    public ProfileController(ProfilePanel view, AccountService accounts) {
        this.view = Objects.requireNonNull(view, "view");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
    }

    public void open() {
        closed = false;
        refresh();
    }

    public void refresh() {
        if (activeWorker != null) {
            return;
        }
        runTask(false, "Φόρτωση προφίλ…", accounts::profile, null, "Αποτυχία φόρτωσης προφίλ.");
    }

    public void close() {
        closed = true;
        if (activeWorker != null && !mutating) {
            activeWorker.cancel(true);
            activeWorker = null;
            view.setBusy(false);
        }
    }

    public boolean isMutating() {
        return mutating && activeWorker != null;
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
                }
                if (closed || isCancelled()) {
                    return;
                }
                view.setBusy(false);
                try {
                    Profile profile = get();
                    view.showProfile(profile);
                    if (successMessage != null) {
                        view.showSuccess(successMessage);
                    } else {
                        view.showLoading(" ");
                    }
                } catch (ExecutionException failure) {
                    Throwable cause = failure.getCause();
                    if (cause instanceof AccountException ae) {
                        view.showError(ae.getMessage());
                    } else {
                        view.showError(fallbackError);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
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
