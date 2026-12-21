package gr.tuc.tuclines.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.BooleanSupplier;
import javax.swing.SwingWorker;

import gr.tuc.tuclines.interfaces.ScenarioInfo;
import gr.tuc.tuclines.simulation.SimulationRunner;
import gr.tuc.tuclines.simulation.SystemClock;
import gr.tuc.tuclines.view.SimulationPanel;

/** Χειρίζεται την κλήση του εξωτερικού σεναρίου και τα ωριαία βήματα εκτός EDT. */
public final class SimulationController {
    private final SimulationPanel view;
    private final SimulationRunner runner;
    private final LocalDate firstDate;
    private final LocalDate lastDate;
    private final BooleanSupplier isAdmin;
    private boolean loading;
    private boolean loaded;
    private boolean running;
    private boolean started;
    private String scenarioId;
    private long revision;
    private volatile boolean stopRequested;

    public SimulationController(SimulationPanel view, SimulationRunner runner, LocalDate firstDate, LocalDate lastDate,
            BooleanSupplier isAdmin) {
        this.view = view;
        this.runner = runner;
        this.firstDate = firstDate;
        this.lastDate = lastDate;
        this.isAdmin = isAdmin;
        var checkpoint = runner.currentCheckpoint();
        if (checkpoint != null) {
            started = true;
            scenarioId = checkpoint.scenarioId();
            view.setFrom(checkpoint.time().toString());
        }
        view.onStart(this::start);
        view.onStop(() -> stopRequested = true);
        view.onReset(this::reset);
    }

    public void close() {
        revision++;
        stopRequested = true;
        loading = false;
        // Το τρέχον βήμα ολοκληρώνεται πριν επιτραπεί νέα εκκίνηση.
        view.setRunning(running);
    }

    public void open() {
        if (loading || loaded || !isAdmin.getAsBoolean()) {
            return;
        }
        long requestRevision = revision;
        loading = true;
        view.append("Φόρτωση σεναρίων προσομοίωσης…");
        new SwingWorker<List<ScenarioInfo>, Void>() {
            @Override
            protected List<ScenarioInfo> doInBackground() throws Exception {
                return runner.listScenarios();
            }

            @Override
            protected void done() {
                if (revision != requestRevision) {
                    return;
                }
                loading = false;
                try {
                    view.showScenarios(get(), scenarioId);
                    loaded = true;
                } catch (ExecutionException failure) {
                    view.append("Αποτυχία λήψης σεναρίων: " + errorMessage(failure.getCause()));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void reset() {
        if (running || !isAdmin.getAsBoolean()) {
            return;
        }
        long requestRevision = revision;
        running = true;
        view.setRunning(true);
        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                runner.reset();
                return null;
            }

            @Override
            protected void done() {
                running = false;
                started = false;
                scenarioId = null;
                view.setFrom(firstDate + "T00:00");
                view.setRunning(false);
                if (revision != requestRevision) {
                    return;
                }
                try {
                    get();
                    view.append("Η προσομοίωση επαναφέρθηκε.");
                } catch (ExecutionException failure) {
                    view.append("Αποτυχία επαναφοράς: " + errorMessage(failure.getCause()));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void start(SimulationPanel.RunRequest request) {
        if (running || request.scenario() == null || !isAdmin.getAsBoolean()) {
            return;
        }
        LocalDateTime from;
        LocalDateTime to;
        try {
            from = LocalDateTime.parse(request.from());
            to = LocalDateTime.parse(request.to());
        } catch (DateTimeParseException invalid) {
            view.append("Συμπλήρωσε έγκυρη ώρα έναρξης και λήξης.");
            return;
        }
        if (!to.isAfter(from) || from.toLocalDate().isBefore(firstDate) || to.toLocalDate().isAfter(lastDate)
                || !from.equals(from.withMinute(0).withSecond(0).withNano(0))
                || !to.equals(to.withMinute(0).withSecond(0).withNano(0))) {
            view.append("Επίλεξε πλήρεις ώρες μέσα στην περίοδο δρομολογίων και λήξη μετά την έναρξη.");
            return;
        }
        if (started && (!request.scenario().id().equals(scenarioId)
                || !from.equals(SystemClock.getInstance().now()))) {
            view.append("Για συνέχεια κράτησε το ίδιο σενάριο και βάλε ως έναρξη την τελευταία ώρα που εκτελέστηκε.");
            return;
        }
        boolean resume = started;
        long requestRevision = revision;
        stopRequested = false;
        running = true;
        view.setRunning(true);
        SwingWorker<Void, String> worker = new SwingWorker<>() {
            private volatile boolean startSucceeded = resume;

            @Override
            protected Void doInBackground() throws Exception {
                runner.setAgencyPriority(request.settlementsFirst());
                if (!resume) {
                    runner.start(request.scenario().id(), firstDate, from);
                    startSucceeded = true;
                    publish("Έναρξη: " + from);
                }
                while (!stopRequested && !isCancelled() && SystemClock.getInstance().now().isBefore(to)) {
                    var events = runner.step();
                    publish("Ώρα προσομοίωσης: " + SystemClock.getInstance().now());
                    publish(events.toArray(String[]::new));
                }
                return null;
            }

            @Override
            protected void process(List<String> messages) {
                if (revision == requestRevision) {
                    messages.forEach(view::append);
                }
            }

            @Override
            protected void done() {
                running = false;
                if (startSucceeded) {
                    started = true;
                    scenarioId = request.scenario().id();
                }
                view.setRunning(false);
                if (startSucceeded) {
                    view.setFrom(SystemClock.getInstance().now().withMinute(0).withSecond(0).withNano(0).toString());
                }
                if (revision != requestRevision) {
                    return;
                }
                try {
                    get();
                    view.append(stopRequested ? "Η προσομοίωση σταμάτησε." : "Η προσομοίωση ολοκληρώθηκε.");
                } catch (java.util.concurrent.CancellationException cancelled) {
                    view.append("Η προσομοίωση σταμάτησε.");
                } catch (ExecutionException failure) {
                    view.append("Σφάλμα προσομοίωσης: " + errorMessage(failure.getCause()));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        worker.execute();
    }

    private static String errorMessage(Throwable failure) {
        if (failure == null || failure.getMessage() == null || failure.getMessage().isBlank()) {
            return "Άγνωστο σφάλμα.";
        }
        return failure.getMessage();
    }
}
