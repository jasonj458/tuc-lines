package gr.tuc.tuclines.validation;

/** Συναρμολογεί την αλυσίδα ελέγχων των αιτημάτων πρακτορείων με τη σωστή σειρά. */
public final class AgencyRequestChain {

    private AgencyRequestChain() {
    }

    /** πρακτορείο → κράτηση του πρακτορείου → δρομολόγιο → θέσεις → πίστωση. Επιστρέφει τον πρώτο κρίκο. */
    public static RequestCheck standard() {
        RequestCheck first = new AgencyExistsCheck();
        first.setNext(new BookingOwnerCheck())
                .setNext(new TripBookableCheck())
                .setNext(new SeatsAvailableCheck())
                .setNext(new CreditCheck());
        return first;
    }
}
