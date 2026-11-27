package app;

import checks.BalanceCheck;
import checks.DailyLimitCheck;
import checks.IbanFormatCheck;
import checks.SuspiciousPatternCheck;
import checks.TransferCheck;
import fees.FeeStrategy;
import fees.FeeStrategyFactory;
import model.TransferRequest;

/**
 * Εκτελεί μια μεταφορά: πρώτα οι έλεγχοι (Chain of Responsibility),
 * μετά η προμήθεια (Strategy).
 */
public class TransferRail {

    private TransferCheck checks;   // ο ΠΡΩΤΟΣ κρίκος της αλυσίδας ελέγχων

    public TransferRail() {
        IbanFormatCheck iban = new IbanFormatCheck();
        SuspiciousPatternCheck suspicious = new SuspiciousPatternCheck();
        BalanceCheck balance = new BalanceCheck();
        DailyLimitCheck daily = new DailyLimitCheck();

        // Η σειρά των ελέγχων ορίζεται μόνο εδώ.
        // Ο έλεγχος ύποπτων μεταφορών μπαίνει πριν από το υπόλοιπο και το όριο:
        // αυτά είναι τυχαία (έως 5000€ και 8000€), άρα ένα ποσό πάνω από 10.000€
        // δεν θα έφτανε ποτέ σε αυτόν αν ήταν τελευταίος.
        iban.setNext(suspicious);
        suspicious.setNext(balance);
        balance.setNext(daily);

        checks = iban;
    }

    public String execute(TransferRequest req) {
        // 1) Chain of Responsibility: έλεγχοι εγκυρότητας
        try {
            checks.handle(req);
        } catch (IllegalStateException e) {
            return "From IBAN:" + req.getFromIban() + " FAIL: " + e.getMessage();
        }

        // 2) Strategy: υπολογισμός προμήθειας
        FeeStrategy feeStrategy = FeeStrategyFactory.getStrategyFor(req);
        double fee = feeStrategy.computeFee(req);

        // 3) Αποτέλεσμα
        double debited = req.getAmount() + fee;
        return "OK: rail=" + req.getRail()
                + ", amount=" + req.getAmount()
                + ", fee=" + String.format("%.2f", fee)
                + ", debited=" + String.format("%.2f", debited);
    }
}
