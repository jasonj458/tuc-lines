package checks;

import java.util.Random;

import model.TransferRequest;

/**
 * Έλεγχος υπολοίπου (δίνεται έτοιμος, ως πρότυπο κρίκου).
 * Στο εργαστήριο δεν υπάρχουν λογαριασμοί: το διαθέσιμο υπόλοιπο
 * προσομοιώνεται με τυχαία τιμή από 0 έως 5000€.
 */
public class BalanceCheck extends BaseCheck {

    @Override
    protected boolean apply(TransferRequest req) {
        Random rand = new Random();
        double balance = rand.nextDouble() * 5000;
        return req.getAmount() <= balance;
    }

    @Override
    protected String failMessage() {
        return "Insufficient balance";
    }
}
