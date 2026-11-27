package checks;

import model.TransferRequest;

/**
 * Επέκταση: έλεγχος ύποπτων μεταφορών.
 * Απλοποιημένος κανόνας: απορρίπτει ποσά πάνω από 10.000€.
 */
public class SuspiciousPatternCheck extends BaseCheck {

    private static final double MAX_AMOUNT = 10000.0;

    @Override
    protected boolean apply(TransferRequest req) {
        return req.getAmount() <= MAX_AMOUNT;
    }

    @Override
    protected String failMessage() {
        return "Suspicious transfer";
    }
}
