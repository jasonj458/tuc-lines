package gr.tuc.tuclines.controller;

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

/** Συνδέει τη φόρμα σύνδεσης/εγγραφής με το {@link AccountService}. */
public final class AuthController {

    private final AuthPanel view;
    private final AccountService accounts;
    private final Consumer<AccountInfo> onAuthenticated;

    private SwingWorker<?, ?> activeWorker;
    private boolean closed;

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
        view.clearPasswords();
        view.showLogin();
        if (promptMessage != null && !promptMessage.isBlank()) {
            view.showInfo(promptMessage);
        }
    }

    public void openRegister() {
        closed = false;
        view.clearPasswords();
        view.showRegister();
    }

    public void close() {
        closed = true;
        if (activeWorker != null) {
            activeWorker.cancel(true);
            activeWorker = null;
        }
        view.clearPasswords();
        view.setBusy(false);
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
        runAuth("Έλεγχος στοιχείων…", () -> accounts.login(cleanUser, password), "Αποτυχία σύνδεσης. Δοκιμάστε ξανά.");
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
        var request = new RegistrationRequest(
                safeStrip(form.username()),
                form.password(),
                safeStrip(form.fullName()),
                safeStrip(form.email()),
                safeStrip(form.phone()),
                form.channel());
        runAuth("Δημιουργία λογαριασμού…", () -> accounts.register(request), "Αποτυχία εγγραφής. Δοκιμάστε ξανά.");
    }

    private void runAuth(String statusMessage, Callable<AccountInfo> work, String fallbackError) {
        view.setBusy(true);
        view.showInfo(statusMessage);
        SwingWorker<AccountInfo, Void> worker = new SwingWorker<>() {
            @Override
            protected AccountInfo doInBackground() throws Exception {
                return work.call();
            }

            @Override
            protected void done() {
                if (activeWorker == this) {
                    activeWorker = null;
                }
                if (closed || isCancelled()) {
                    return;
                }
                view.setBusy(false);
                try {
                    AccountInfo info = get();
                    view.clearPasswords();
                    view.showInfo(" ");
                    onAuthenticated.accept(info);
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
