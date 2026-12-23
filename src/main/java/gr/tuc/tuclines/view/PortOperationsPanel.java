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
    private final JButton exit = UiTheme.secondaryButton("Προσωρινή έξοδος");
    private final JButton reenter = UiTheme.secondaryButton("Επανείσοδος");
    private final JButton depart = UiTheme.secondaryButton("Αναχώρηση");
    private final JButton arrive = UiTheme.secondaryButton("Άφιξη");
    private final JLabel portBanner = new JLabel(" ");
    private final JLabel status = new JLabel(" ");

    public PortOperationsPanel() {
        super(new BorderLayout(8, 8));
        setName("portOperationsPanel");
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        portBanner.setName("portAssignedBanner");
        add(portBanner, BorderLayout.NORTH);

        var checkInFields = new JPanel(new GridLayout(0, 2, 8, 6));
        checkInFields.setBorder(BorderFactory.createTitledBorder("Check-in επιβάτη ή οχήματος"));
        addField(checkInFields, "Κράτηση", booking, "portBooking");
        addField(checkInFields, "Εισιτήριο", ticket, "portTicket");
        addField(checkInFields, "Ταυτότητα ή πινακίδα", document, "portDocument");
        addField(checkInFields, "Αρ. δικαιολογητικού", proof, "portProof");
        checkIn.setName("portCheckIn");
        checkInFields.add(new JLabel());
        checkInFields.add(checkIn);
        exit.setName("portExit");
        reenter.setName("portReenter");
        checkInFields.add(exit);
        checkInFields.add(reenter);

        var tripFields = new JPanel(new GridLayout(0, 2, 8, 6));
        tripFields.setBorder(BorderFactory.createTitledBorder("Αναχώρηση / Άφιξη δρομολογίου"));
        addField(tripFields, "Κωδικός δρομολογίου", trip, "portTrip");
        depart.setName("portDepart");
        arrive.setName("portArrive");
        tripFields.add(depart);
        tripFields.add(arrive);

        var center = new JPanel(new BorderLayout(8, 10));
        center.add(checkInFields, BorderLayout.NORTH);
        center.add(tripFields, BorderLayout.SOUTH);
        add(center, BorderLayout.CENTER);
        status.setName("portOperationsStatus");
        add(status, BorderLayout.SOUTH);
    }

    public void setAssignedPort(String portCode) {
        portBanner.setText(portCode == null || portCode.isBlank() ? " " : "Λιμάνι αρμοδιότητας: " + portCode);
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
        checkIn.addActionListener(event -> action.accept(input()));
    }

    public void onExit(Consumer<CheckIn> action) {
        exit.addActionListener(event -> action.accept(input()));
    }

    public void onReenter(Consumer<CheckIn> action) {
        reenter.addActionListener(event -> action.accept(input()));
    }

    private CheckIn input() {
        return new CheckIn(booking.getText().strip(), ticket.getText().strip(),
                document.getText().strip(), proof.getText().strip());
    }

    public void onDepart(Consumer<String> action) {
        depart.addActionListener(event -> action.accept(trip.getText().strip()));
    }

    public void onArrive(Consumer<String> action) {
        arrive.addActionListener(event -> action.accept(trip.getText().strip()));
    }

    public void setBusy(boolean busy) {
        booking.setEnabled(!busy);
        ticket.setEnabled(!busy);
        document.setEnabled(!busy);
        proof.setEnabled(!busy);
        trip.setEnabled(!busy);
        checkIn.setEnabled(!busy);
        exit.setEnabled(!busy);
        reenter.setEnabled(!busy);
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
