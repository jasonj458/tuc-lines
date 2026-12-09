# TUC Lines

Ομαδικό έργο του ΠΛΗ302 (Σχεδίαση και Ανάπτυξη Πληροφοριακών Συστημάτων) στο Πολυτεχνείο Κρήτης. Το TUC Lines αφορά ακτοπλοϊκές κρατήσεις, έκδοση εισιτηρίων και προσομοίωση δρομολογίων.

| Διαδρομή | Περιεχόμενο |
| --- | --- |
| [src/main/java](src/main/java) | Κώδικας της εφαρμογής, στο πακέτο `gr.tuc.tuclines` (MVC: `model`, `view`, `controller`, και `dao`, `service`, `simulation`, `integration`, `interfaces`). |
| [lib](lib) | [tucmock-client.jar](lib/tucmock-client.jar): το αμετάβλητο API του mock server, δηλωμένο στο `pom.xml`. |
| [data/demo](data/demo) | Θέσεις για τα αρχικά δεδομένα (CSV/JSON) και τα σενάρια επίδειξης. |
| [docs](docs) | Ανάλυση απαιτήσεων, Αναφορά Φάσης ΙΙ, UML και [χάρτης μοτίβων](docs/design-patterns.md). |
| [course-code](course-code) | Κώδικας και παραδείγματα εργαστηρίων. Τα παραδείγματα ανοίγουν χωριστά από το Maven project. |

Τα αρχεία με κατάληξη `.placeholder` δείχνουν πού θα μπουν τα παραδοτέα που εκκρεμούν.

## Μεταγλώττιση και δοκιμές

Χρειάζονται JDK 17 και Maven. Από τον κεντρικό φάκελο τρέξε `mvn compile` για μεταγλώττιση.

Οι δοκιμές της εφαρμογής ανήκουν σε ξεχωριστό branch δοκιμών. Από εκεί εκτελούνται με `mvn test`.

Για τις ρυθμίσεις του mock server, χρησιμοποίησε το [.env.example](.env.example) ως πρότυπο για το τοπικό `.env`.

Οι εκκρεμότητες του έργου καταγράφονται στα [Issues](https://github.com/jasonj458/tuc-lines/issues).
