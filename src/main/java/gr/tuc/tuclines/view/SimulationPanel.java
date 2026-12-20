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
    public record RunRequest(ScenarioInfo scenario, String from, String to) { }

    private final JComboBox<ScenarioInfo> scenarios = new JComboBox<>();
    private final JTextField from;
    private final JTextField to;
    private final JButton start = UiTheme.primaryButton("Έναρξη");
    private final JButton stop = UiTheme.secondaryButton("Παύση μετά το βήμα");
    private final JTextArea events = new JTextArea(15, 58);

    public SimulationPanel(LocalDate first, LocalDate last) {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        from = new JTextField(first + "T00:00");
        to = new JTextField(last + "T23:00");
        scenarios.setName("simulationScenario");
        from.setName("simulationFrom");
        to.setName("simulationTo");
        start.setName("simulationStart");
        stop.setName("simulationStop");
        events.setName("simulationEvents");
        events.setEditable(false);
        scenarios.setRenderer((list, value, index, selected, focused) -> {
            var renderer = new javax.swing.DefaultListCellRenderer();
            return renderer.getListCellRendererComponent(list,
                    value == null ? "" : value.id() + "  " + value.description(), index, selected, focused);
        });
        var fields = new JPanel(new GridLayout(0, 2, 8, 6));
        fields.add(UiTheme.hintLabel("Σενάριο"));
        fields.add(scenarios);
        fields.add(UiTheme.hintLabel("Έναρξη (ΕΕΕΕ-ΜΜ-ΗΗTΩΩ:00)"));
        fields.add(from);
        fields.add(UiTheme.hintLabel("Λήξη (ΕΕΕΕ-ΜΜ-ΗΗTΩΩ:00)"));
        fields.add(to);
        fields.add(start);
        fields.add(stop);
        add(fields, BorderLayout.NORTH);
        add(new JScrollPane(events), BorderLayout.CENTER);
        setRunning(false);
    }

    public void onStart(Consumer<RunRequest> action) {
        start.addActionListener(event -> action.accept(new RunRequest((ScenarioInfo) scenarios.getSelectedItem(),
                from.getText().strip(), to.getText().strip())));
    }

    public void onStop(Runnable action) {
        stop.addActionListener(event -> action.run());
    }

    public void showScenarios(List<ScenarioInfo> entries) {
        scenarios.removeAllItems();
        entries.forEach(scenarios::addItem);
        setRunning(false);
    }

    public void setRunning(boolean running) {
        start.setEnabled(!running && scenarios.getItemCount() > 0);
        stop.setEnabled(running);
        scenarios.setEnabled(!running);
        from.setEnabled(!running);
        to.setEnabled(!running);
    }

    public void append(String message) {
        events.append(message + System.lineSeparator());
        events.setCaretPosition(events.getDocument().getLength());
    }
}
