package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

import gr.tuc.tuclines.interfaces.ScenarioInfo;

public final class SimulationPanel extends JPanel {
    public record RunRequest(ScenarioInfo scenario, String from, String to, boolean settlementsFirst) { }

    private final JComboBox<ScenarioInfo> scenarios = new JComboBox<>();
    private final JComboBox<String> priority = new JComboBox<>(
            new String[] {"Σειρά άφιξης", "Πρώτα εξοφλήσεις"});
    private final JTextField from;
    private final JTextField to;
    private final JButton start = UiTheme.primaryButton("Έναρξη");
    private final JButton stop = UiTheme.secondaryButton("Παύση μετά το βήμα");
    private final JButton reset = UiTheme.secondaryButton("Επαναφορά");
    private final JTextArea events = new JTextArea(15, 58);

    public SimulationPanel(LocalDate first, LocalDate last) {
        super(new BorderLayout(8, 8));
        setName("simulationPanel");
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        from = new JTextField(first + "T00:00");
        to = new JTextField(last + "T23:00");
        scenarios.setName("simulationScenario");
        from.setName("simulationFrom");
        to.setName("simulationTo");
        start.setName("simulationStart");
        stop.setName("simulationStop");
        reset.setName("simulationReset");
        events.setName("simulationEvents");
        events.setEditable(false);
        var cellRenderer = new javax.swing.DefaultListCellRenderer();
        scenarios.setRenderer((list, value, index, selected, focused) -> cellRenderer.getListCellRendererComponent(
                list, value == null ? "" : value.id() + "  " + value.description(), index, selected, focused));
        var fields = new JPanel(new GridLayout(0, 2, 8, 6));
        fields.add(UiTheme.hintLabel("Σενάριο"));
        fields.add(scenarios);
        fields.add(UiTheme.hintLabel("Προτεραιότητα αιτημάτων πρακτορείων"));
        fields.add(priority);
        fields.add(UiTheme.hintLabel("Έναρξη (ΕΕΕΕ-ΜΜ-ΗΗTΩΩ:00)"));
        fields.add(from);
        fields.add(UiTheme.hintLabel("Λήξη (ΕΕΕΕ-ΜΜ-ΗΗTΩΩ:00)"));
        fields.add(to);
        var controls = new JPanel();
        controls.add(start);
        controls.add(stop);
        controls.add(reset);
        var north = new JPanel(new BorderLayout(0, 8));
        north.add(fields, BorderLayout.CENTER);
        north.add(controls, BorderLayout.SOUTH);
        add(north, BorderLayout.NORTH);
        add(new JScrollPane(events), BorderLayout.CENTER);
        setRunning(false);
    }

    public void onStart(Consumer<RunRequest> action) {
        start.addActionListener(event -> action.accept(new RunRequest((ScenarioInfo) scenarios.getSelectedItem(),
                from.getText().strip(), to.getText().strip(), priority.getSelectedIndex() == 1)));
    }

    public void onStop(Runnable action) {
        stop.addActionListener(event -> action.run());
    }

    public void onReset(Runnable action) {
        reset.addActionListener(event -> action.run());
    }

    public void setFrom(String value) {
        from.setText(value);
    }

    public void showScenarios(List<ScenarioInfo> entries, String activeScenarioId) {
        scenarios.removeAllItems();
        entries.forEach(scenarios::addItem);
        entries.stream().filter(entry -> entry.id().equals(activeScenarioId)).findFirst()
                .ifPresent(scenarios::setSelectedItem);
        setRunning(false);
    }

    public void setRunning(boolean running) {
        start.setEnabled(!running && scenarios.getItemCount() > 0);
        stop.setEnabled(running);
        reset.setEnabled(!running);
        scenarios.setEnabled(!running);
        priority.setEnabled(!running);
        from.setEnabled(!running);
        to.setEnabled(!running);
    }

    public void append(String message) {
        events.append(message + System.lineSeparator());
        events.setCaretPosition(events.getDocument().getLength());
    }
}
