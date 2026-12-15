package gr.tuc.tuclines.model.users;

/** Guards user association checks and list mutations across owners. */
final class UserAssociations {

    static final Object LOCK = new Object();

    private UserAssociations() {
    }
}
