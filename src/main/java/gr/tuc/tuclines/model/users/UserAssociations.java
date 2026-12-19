package gr.tuc.tuclines.model.users;

/** Guards user association checks and list mutations across owners. */
public final class UserAssociations {

    /** Shared by user associations and booking ownership checks. */
    public static final Object LOCK = new Object();

    private UserAssociations() {
    }
}
