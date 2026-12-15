package gr.tuc.tuclines.model.users;

import java.util.Objects;

import gr.tuc.tuclines.model.network.Port;

public class PortStaff extends User {

    private final String staffId;
    private final Port port;

    public PortStaff(String username, String password, String staffId, Port port) {
        super(username, password);
        this.staffId = Objects.requireNonNull(staffId, "staffId");
        this.port = Objects.requireNonNull(port, "port");
    }

    public String getStaffId() {
        return staffId;
    }

    public Port getPort() {
        return port;
    }
}
