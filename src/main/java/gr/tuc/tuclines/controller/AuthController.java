package gr.tuc.tuclines.controller;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.AccountException;
import gr.tuc.tuclines.interfaces.AccountService;
import gr.tuc.tuclines.interfaces.AccountService.AccountInfo;
import gr.tuc.tuclines.interfaces.AccountService.RegistrationRequest;
import gr.tuc.tuclines.view.AuthPanel;
import gr.tuc.tuclines.view.AuthPanel.RegistrationForm;
import gr.tuc.tuclines.view.DatePickerField;

/** Συνδέει τη φόρμα σύνδεσης/εγγραφής με το {@link AccountService}. */
public final class AuthController {

    private final AuthPanel view;
    private final AccountService accounts;
    private final Consumer<AccountInfo> onAuthenticated;

    private SwingWorker<?, ?> activeWorker;
    private boolean mutating;
    private boolean closed;
    private Runnable pendingLeave;

    public AuthController(AuthPanel view, AccountService accounts, Consumer<AccountInfo> onAuthenticated) {
        this.view = Objects.requireNonNull(view, "view");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.onAuthenticated = Objects.requireNonNull(onAuthenticated, "onAuthenticated");
    }

    public void openLogin() {
        openLogin(null);
    }

    public void openLogin(String promptMessage) {
        closed = false;
        pendingLeave = null;
        view.clearPasswords();
        view.showLogin();
        if (promptMessage != null && !promptMessage.isBlank()) {
            view.showInfo(promptMessage);
        }
    }

    public void openRegister() {
        closed = false;
        pendingLeave = null;
        view.clearPasswords();
        view.showRegister();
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
            view.showInfo("Ολοκλήρωση εγγραφής…");
            return;
        }
        next.run();
    }

    public void close() {
        closed = true;
        pendingLeave = null;
        if (activeWorker != null && !mutating) {
            activeWorker.cancel(true);
            activeWorker = null;
            view.setBusy(false);
        }
        view.clearPasswords();
    }

    public void login(String username, String password) {
        if (activeWorker != null) {
            return;
        }
        String cleanUser = username == null ? "" : username.strip();
        if (cleanUser.isEmpty() || password == null || password.isEmpty()) {
            view.showError("Συμπληρώστε όνομα χρήστη και κωδικό πρόσβασης.");
            return;
        }
        runAuth(false, "Έλεγχος στοιχείων…", () -> accounts.login(cleanUser, password),
                "Αποτυχία σύνδεσης. Δοκιμάστε ξανά.");
    }

    public void register(RegistrationForm form) {
        if (activeWorker != null) {
            return;
        }
        if (form == null) {
            view.showError("Συμπληρώστε τα στοιχεία εγγραφής.");
            return;
        }
        if (!Objects.equals(form.password(), form.confirmPassword())) {
            view.showError("Οι κωδικοί πρόσβασης δεν ταιριάζουν.");
            return;
        }
        LocalDate dateOfBirth;
        try {
            dateOfBirth = LocalDate.parse(safeStrip(form.dateOfBirth()), DatePickerField.DATE_FORMAT);
        } catch (DateTimeParseException invalid) {
            view.showError("Συμπληρώστε την ημερομηνία γέννησης ως ΗΗ/ΜΜ/ΕΕΕΕ.");
            return;
        }
        var request = new RegistrationRequest(
                safeStrip(form.username()),
                form.password(),
                safeStrip(form.fullName()),
                safeStrip(form.email()),
                safeStrip(form.phone()),
                form.channel(),
                dateOfBirth);
        runAuth(true, "Δημιουργία λογαριασμού…", () -> accounts.register(request),
                "Αποτυχία εγγραφής. Δοκιμάστε ξανά.");
    }

    private void runAuth(boolean isMutation, String statusMessage, Callable<AccountInfo> work,
            String fallbackError) {
        mutating = isMutation;
        view.setBusy(true);
        view.showInfo(statusMessage);
        SwingWorker<AccountInfo, Void> worker = new SwingWorker<>() {
            @Override
            protected AccountInfo doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                boolean wasMutation = mutating;
                if (activeWorker == this) {
                    activeWorker = null;
                    mutating = false;
                    view.setBusy(false);
                }
                if (isCancelled() && !wasMutation) {
                    return;
                }
                try {
                    AccountInfo info = get();
                    view.clearPasswords();
                    if (!closed) {
                        view.showInfo(" ");
                    }
                    // Η εγγραφή αποθηκεύει τον λογαριασμό, οπότε δεν καταπίνουμε την επιβεβαίωση.
                    if (!closed || wasMutation) {
                        pendingLeave = null;
                        onAuthenticated.accept(info);
                    }
                } catch (ExecutionException failure) {
                    if (!closed) {
                        Throwable cause = failure.getCause();
                        if (cause instanceof AccountException ae) {
                            view.showError(ae.getMessage());
                        } else {
                            view.showError(fallbackError);
                        }
                    }
                } catch (InterruptedException interrupted) {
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
