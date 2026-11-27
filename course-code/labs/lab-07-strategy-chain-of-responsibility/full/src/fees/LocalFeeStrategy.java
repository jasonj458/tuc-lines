package fees;

import model.TransferRequest;

/**
 * Στρατηγική προμήθειας για μεταφορές LOCAL (δίνεται έτοιμη, ως πρότυπο).
 * Κανόνας: 0€ αν το ποσό είναι <= 500€, αλλιώς 1€.
 */
public class LocalFeeStrategy implements FeeStrategy {

    @Override
    public double computeFee(TransferRequest req) {
        return req.getAmount() <= 500.0 ? 0.0 : 1.0;
    }
}
