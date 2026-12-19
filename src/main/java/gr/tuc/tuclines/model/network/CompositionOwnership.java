package gr.tuc.tuclines.model.network;

/** Guards composition ownership checks and child-list mutations across owners. */
final class CompositionOwnership {

    static final Object LOCK = new Object();

    private CompositionOwnership() {
    }
}
