package fees;

import model.TransferRequest;

/**
 * Στρατηγική προμήθειας για μεταφορές SEPA.
 * Κανόνας: 0,1% του ποσού και 2€ επιπλέον.
 */
public class SepaFeeStrategy implements FeeStrategy {

    @Override
    public double computeFee(TransferRequest req) {
        return req.getAmount() * 0.001 + 2.0;
    }
}
