package gr.tuc.tuclines.validation;

/** Συναρμολογεί την αλυσίδα ελέγχων των αιτημάτων πρακτορείων με τη σωστή σειρά. */
public final class AgencyRequestChain {

    private AgencyRequestChain() {
    }

    /** πρακτορείο → δρομολόγιο → θέσεις → πίστωση. Επιστρέφει τον πρώτο κρίκο. */
    public static RequestCheck standard() {
        RequestCheck first = new AgencyExistsCheck();
        first.setNext(new TripBookableCheck())
                .setNext(new SeatsAvailableCheck())
                .setNext(new CreditCheck());
        return first;
    }
}
