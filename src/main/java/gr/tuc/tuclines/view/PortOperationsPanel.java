package gr.tuc.tuclines.view;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class PortOperationsPanel extends JPanel {
    public record CheckIn(String booking, String ticket, String document, String proof) { }

    private final JTextField booking = new JTextField();
    private final JTextField ticket = new JTextField();
    private final JTextField document = new JTextField();
    private final JTextField proof = new JTextField();
    private final JTextField trip = new JTextField();
    private final JButton checkIn = UiTheme.primaryButton("Καταχώριση check-in");
    private final JButton depart = UiTheme.secondaryButton("Αναχώρηση");
    private final JButton arrive = UiTheme.secondaryButton("Άφιξη");
    private final JLabel status = new JLabel(" ");

    public PortOperationsPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        var fields = new JPanel(new GridLayout(0, 2, 8, 6));
        addField(fields, "Κράτηση", booking, "portBooking");
        addField(fields, "Εισιτήριο", ticket, "portTicket");
        addField(fields, "Ταυτότητα ή πινακίδα", document, "portDocument");
        addField(fields, "Αρ. δικαιολογητικού", proof, "portProof");
        checkIn.setName("portCheckIn");
        fields.add(new JLabel());
        fields.add(checkIn);
        addField(fields, "Κωδικός δρομολογίου", trip, "portTrip");
        depart.setName("portDepart");
        arrive.setName("portArrive");
        fields.add(depart);
        fields.add(arrive);
        add(fields, BorderLayout.CENTER);
        status.setName("portOperationsStatus");
        add(status, BorderLayout.SOUTH);
    }

    private static void addField(JPanel fields, String label, JTextField input, String name) {
        var caption = UiTheme.hintLabel(label);
        caption.setLabelFor(input);
        input.setName(name);
        input.setColumns(22);
        fields.add(caption);
        fields.add(input);
    }

    public void onCheckIn(Consumer<CheckIn> action) {
        checkIn.addActionListener(event -> action.accept(new CheckIn(booking.getText().strip(),
                ticket.getText().strip(), document.getText().strip(), proof.getText().strip())));
    }

    public void onDepart(Consumer<String> action) {
        depart.addActionListener(event -> action.accept(trip.getText().strip()));
    }

    public void onArrive(Consumer<String> action) {
        arrive.addActionListener(event -> action.accept(trip.getText().strip()));
    }

    public void setBusy(boolean busy) {
        checkIn.setEnabled(!busy);
        depart.setEnabled(!busy);
        arrive.setEnabled(!busy);
    }

    public void showResult(String message) {
        status.setText(message);
    }

    public void clear() {
        booking.setText("");
        ticket.setText("");
        document.setText("");
        proof.setText("");
        trip.setText("");
        status.setText(" ");
    }
}
