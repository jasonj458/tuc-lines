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
    private volatile boolean stopRequested;

    public SimulationController(SimulationPanel view, SimulationRunner runner, LocalDate firstDate, LocalDate lastDate,
            BooleanSupplier isAdmin) {
        this.view = view;
        this.runner = runner;
        this.firstDate = firstDate;
        this.lastDate = lastDate;
        this.isAdmin = isAdmin;
        view.onStart(this::start);
        view.onStop(() -> stopRequested = true);
    }

    public void open() {
        if (loading || loaded || !isAdmin.getAsBoolean()) {
            return;
        }
        loading = true;
        new SwingWorker<List<ScenarioInfo>, Void>() {
            @Override
            protected List<ScenarioInfo> doInBackground() throws Exception {
                return runner.listScenarios();
            }

            @Override
            protected void done() {
                loading = false;
                try {
                    view.showScenarios(get());
                    loaded = true;
                } catch (ExecutionException failure) {
                    view.append("Αποτυχία λήψης σεναρίων: " + failure.getCause().getMessage());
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
        stopRequested = false;
        running = true;
        view.setRunning(true);
        new SwingWorker<Void, String>() {
            @Override
            protected Void doInBackground() throws Exception {
                if (!resume) {
                    runner.start(request.scenario().id(), firstDate, from);
                    publish("Έναρξη: " + from);
                }
                while (!stopRequested && SystemClock.getInstance().now().isBefore(to)) {
                    var events = runner.step();
                    publish("Ώρα προσομοίωσης: " + SystemClock.getInstance().now());
                    publish(events.toArray(String[]::new));
                }
                return null;
            }

            @Override
            protected void process(List<String> messages) {
                messages.forEach(view::append);
            }

            @Override
            protected void done() {
                running = false;
                view.setRunning(false);
                try {
                    get();
                    started = true;
                    scenarioId = request.scenario().id();
                    view.append(stopRequested ? "Η προσομοίωση σταμάτησε." : "Η προσομοίωση ολοκληρώθηκε.");
                } catch (ExecutionException failure) {
                    view.append("Σφάλμα προσομοίωσης: " + failure.getCause().getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
