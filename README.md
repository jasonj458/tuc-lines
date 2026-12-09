# TUC Lines

Ομαδικό έργο του ΠΛΗ302 (Σχεδίαση και Ανάπτυξη Πληροφοριακών Συστημάτων) στο Πολυτεχνείο Κρήτης. Το TUC Lines αφορά ακτοπλοϊκές κρατήσεις, έκδοση εισιτηρίων και προσομοίωση δρομολογίων.

| Διαδρομή | Περιεχόμενο |
| --- | --- |
| [src/main/java](src/main/java) | Κώδικας της εφαρμογής, στο πακέτο `gr.tuc.tuclines` (MVC: `model`, `view`, `controller`, και `dao`, `service`, `simulation`, `integration`). |
| [src/test/java](src/test/java) | Δοκιμές της εφαρμογής. |
| [lib](lib) | [tucmock-client.jar](lib/tucmock-client.jar): το αμετάβλητο API του mock server, δηλωμένο στο `pom.xml`. |
| [data/demo](data/demo) | Αρχικά δεδομένα (CSV/JSON) και σενάρια επίδειξης. |
| [docs](docs) | Εκφώνηση, ανάλυση απαιτήσεων, αναφορές Φάσεων Ι–ΙΙΙ, UML και [χάρτης μοτίβων](docs/design-patterns.md). |
| [course-code](course-code) | Κώδικας εργαστηρίων και πηγαίος κώδικας του mock client. Τα παραδείγματα ανοίγουν χωριστά από το Maven project. |

Αρχεία με κατάληξη `.placeholder` κρατούν τη θέση υλικού που λείπει ακόμη· αντικαθίστανται από το πραγματικό αρχείο.

Χρειάζονται JDK 17 και Maven. Από τον κεντρικό φάκελο, `mvn test` για μεταγλώττιση και δοκιμές. Για τον mock server αντέγραψε το [.env.example](.env.example) σε `.env` και βάλε το κλειδί της ομάδας.

Οι εκκρεμότητες του έργου καταγράφονται στα [Issues](https://github.com/jasonj458/tuc-lines/issues).
