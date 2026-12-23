package gr.tuc.tuclines.dao.json;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import gr.tuc.tuclines.interfaces.PortDAO;
import gr.tuc.tuclines.interfaces.UserDAO;
import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.users.Admin;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.model.users.PaymentMethod;
import gr.tuc.tuclines.model.users.PaymentMethodType;
import gr.tuc.tuclines.model.users.PortStaff;
import gr.tuc.tuclines.model.users.User;

/**
 * Χρήστες κάθε ρόλου στο {@code users.json}. Το πεδίο {@code role} λέει ποια υποκλάση
 * του {@link User} θα δημιουργηθεί στη φόρτωση. Οι κρατήσεις και οι ειδοποιήσεις του
 * πελάτη ανήκουν στην εκτέλεση και δεν γράφονται εδώ.
 */
final class JsonUserDAO extends JsonDAO<User> implements UserDAO {

    private final PortDAO ports;

    JsonUserDAO(Path file, PortDAO ports) {
        super(file);
        this.ports = ports;
        load();
    }

    /** Το λιμάνι του υπαλλήλου πρέπει να είναι το ίδιο αντικείμενο με αυτό του PortDAO. */
    @Override
    protected String entityId(User user) {
        return user.getUsername();
    }

    @Override
    protected void check(User user) {
        if (user instanceof PortStaff staff && port(staff.getPort().getPortCode()) != staff.getPort()) {
            throw new IllegalArgumentException("staff " + staff.getUsername() + " must use the stored port object");
        }
    }

    @Override
    protected Map<String, Object> toJson(User user) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("username", user.getUsername());
        json.put("password", user.getPassword());
        if (user instanceof Customer customer) {
            json.put("role", "CUSTOMER");
            json.put("fullName", customer.getFullName());
            json.put("email", customer.getEmail());
            json.put("phone", customer.getPhone());
            json.put("billingDetails", customer.getBillingDetails());
            ChannelType channel = customer.getNotificationChannel();
            json.put("notificationChannel", channel == null ? null : channel.name());
            LocalDate born = customer.getDateOfBirth();
            json.put("dateOfBirth", born == null ? null : born.toString());
            List<Object> methods = new ArrayList<>();
            for (PaymentMethod method : customer.getPaymentMethods()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("type", method.getMethodType().name());
                item.put("details", method.getDetails());
                item.put("isDefault", method.getIsDefault());
                methods.add(item);
            }
            json.put("paymentMethods", methods);
        } else if (user instanceof PortStaff staff) {
            json.put("role", "PORT_STAFF");
            json.put("staffId", staff.getStaffId());
            json.put("port", staff.getPort().getPortCode());
        } else if (user instanceof Admin admin) {
            json.put("role", "ADMIN");
            json.put("adminId", admin.getAdminId());
        } else {
            throw new IllegalArgumentException("Άγνωστος ρόλος χρήστη: " + user.getClass().getSimpleName());
        }
        return json;
    }

    @Override
    protected User fromJson(Map<String, Object> json) {
        String username = text(json, "username");
        String password = text(json, "password");
        String role = String.valueOf(text(json, "role"));
        switch (role) {
            case "CUSTOMER": {
                String channel = text(json, "notificationChannel");
                Customer customer = new Customer(username, password, text(json, "fullName"),
                        text(json, "email"), text(json, "phone"), text(json, "billingDetails"),
                        channel == null ? null : ChannelType.valueOf(channel));
                String born = text(json, "dateOfBirth");        // λείπει από παλαιότερα αρχεία
                customer.setDateOfBirth(born == null ? null : LocalDate.parse(born));
                for (Object item : list(json, "paymentMethods")) {
                    Map<String, Object> method = object(item, "paymentMethods");
                    PaymentMethodType type = PaymentMethodType.valueOf(text(method, "type"));
                    String details = text(method, "details");
                    if (type == PaymentMethodType.CARD && details != null) {
                        String digits = details.replaceAll("[\\s*•-]", "");
                        if (digits.matches("[0-9]{13,19}")) {
                            details = "•••• " + digits.substring(digits.length() - 4);
                        }
                    }
                    customer.addPaymentMethod(new PaymentMethod(type, details, bool(method, "isDefault")));
                }
                return customer;
            }
            case "PORT_STAFF":
                return new PortStaff(username, password, text(json, "staffId"), port(text(json, "port")));
            case "ADMIN":
                return new Admin(username, password, text(json, "adminId"));
            default:
                throw new IllegalArgumentException("άγνωστος ρόλος " + role);
        }
    }

    private Port port(String code) {
        return ports.findById(code)
                .orElseThrow(() -> new IllegalArgumentException("άγνωστο λιμάνι " + code));
    }
}
