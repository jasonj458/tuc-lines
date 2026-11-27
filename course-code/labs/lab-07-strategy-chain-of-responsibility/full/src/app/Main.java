package app;

import model.TransferRequest;
import static model.TransferRequest.Rail.*;

public class Main {
    public static void main(String[] args) {
        TransferRail svc = new TransferRail();

        // Το υπόλοιπο και το ημερήσιο όριο είναι τυχαία:
        // οι μεταφορές 1, 2 και 4 άλλοτε βγαίνουν OK και άλλοτε απορρίπτονται.

        TransferRequest okLocal = new TransferRequest("GR00123456", "GR00999999", 120.0, LOCAL);
        System.out.println(svc.execute(okLocal));     // OK με fee=0.00

        TransferRequest bigSwift = new TransferRequest("GR00223456", "GR00SWIFT1", 3000.0, SWIFT);
        System.out.println(svc.execute(bigSwift));    // OK με fee=6.00

        TransferRequest badIban = new TransferRequest("XX00123456", "GR00999999", 50.0, SEPA);
        System.out.println(svc.execute(badIban));     // πάντα FAIL: Invalid IBAN format

        TransferRequest localHigh = new TransferRequest("GR00323456", "GR00999999", 2000.0, LOCAL);
        System.out.println(svc.execute(localHigh));   // OK με fee=1.00

        // Επέκταση: SuspiciousPatternCheck
        TransferRequest suspicious = new TransferRequest("GR00423456", "GR00999999", 15000.0, SWIFT);
        System.out.println(svc.execute(suspicious));  // πάντα FAIL: Suspicious transfer
    }
}
