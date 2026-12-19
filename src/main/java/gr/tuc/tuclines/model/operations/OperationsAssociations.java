package gr.tuc.tuclines.model.operations;

/** Κοινό lock για τις αντιστρέψιμες συσχετίσεις του πακέτου operations. */
public final class OperationsAssociations {

    public static final Object LOCK = new Object();

    private OperationsAssociations() {
    }
}
