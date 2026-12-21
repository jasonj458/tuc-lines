package gr.tuc.tuclines.model.booking;

public enum PassengerCategory {
    ADULT,
    INFANT,
    CHILD,
    STUDENT,
    ISLAND_RESIDENT,
    LARGE_FAMILY,
    DISABLED,
    DISABLED_COMPANION;

    public boolean requiresDiscountDocument() {
        return switch (this) {
            case STUDENT, ISLAND_RESIDENT, LARGE_FAMILY, DISABLED, DISABLED_COMPANION -> true;
            default -> false;
        };
    }
}
