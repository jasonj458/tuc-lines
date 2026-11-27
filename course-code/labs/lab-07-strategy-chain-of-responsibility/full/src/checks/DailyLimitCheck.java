package checks;

import java.util.Random;

import model.TransferRequest;

/**
 * Έλεγχος ημερήσιου ορίου (δίνεται έτοιμος).
 * Το όριο της ημέρας προσομοιώνεται με τυχαία τιμή από 0 έως 8000€.
 */
public class DailyLimitCheck extends BaseCheck {

    @Override
    protected boolean apply(TransferRequest req) {
        Random rand = new Random();
        double limit = rand.nextDouble() * 8000;
        return req.getAmount() <= limit;
    }

    @Override
    protected String failMessage() {
        return "Daily limit exceeded";
    }
}
