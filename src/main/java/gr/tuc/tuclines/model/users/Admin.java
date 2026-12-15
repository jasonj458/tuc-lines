package gr.tuc.tuclines.model.users;

import java.util.Objects;

public class Admin extends User {

    private final String adminId;

    public Admin(String username, String password, String adminId) {
        super(username, password);
        this.adminId = Objects.requireNonNull(adminId, "adminId");
    }

    public String getAdminId() {
        return adminId;
    }
}
