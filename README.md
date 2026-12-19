# TUC Lines

[![Build](https://github.com/jasonj458/tuc-lines/actions/workflows/build.yml/badge.svg)](https://github.com/jasonj458/tuc-lines/actions/workflows/build.yml)

Ομαδικό έργο του ΠΛΗ302 (Σχεδίαση και Ανάπτυξη Πληροφοριακών Συστημάτων) στο Πολυτεχνείο Κρήτης. Το TUC Lines αφορά ακτοπλοϊκές κρατήσεις, έκδοση εισιτηρίων και προσομοίωση δρομολογίων.

| Διαδρομή | Περιεχόμενο |
| --- | --- |
| [src/main/java](src/main/java) | Κώδικας της εφαρμογής, στο πακέτο `gr.tuc.tuclines` (MVC: `model`, `view`, `controller`, και `dao`, `service`, `simulation`, `integration`, `interfaces`). |
| [lib](lib) | [tucmock-client.jar](lib/tucmock-client.jar): το αμετάβλητο API του mock server, δηλωμένο στο `pom.xml`. |
| [data/demo](data/demo) | Θέσεις για τα αρχικά δεδομένα (CSV/JSON) και τα σενάρια επίδειξης. |
| [docs](docs) | Ανάλυση απαιτήσεων, Αναφορά Φάσης ΙΙ, UML και [χάρτης μοτίβων](docs/design-patterns.md). |
| [course-code](course-code) | Κώδικας και παραδείγματα εργαστηρίων. Τα παραδείγματα ανοίγουν χωριστά από το Maven project. |

Τα αρχεία με κατάληξη `.placeholder` δείχνουν πού θα μπουν τα παραδοτέα που εκκρεμούν.

## Κοινό ρολόι

Ο κώδικας δεν καλεί `LocalDateTime.now()` απευθείας. Το «τώρα» της εφαρμογής δίνει μόνο το `SystemClock.getInstance().now()` ([SystemClock](src/main/java/gr/tuc/tuclines/simulation/SystemClock.java), Singleton). Η προσομοίωση ορίζει τον χρόνο με `setTime(...)` και τον προχωρά με `advanceHours(...)`.

## Μεταγλώττιση και δοκιμές

Χρειάζονται JDK 17 και Maven. Από τον κεντρικό φάκελο τρέξε `mvn compile` για μεταγλώττιση.

Για να μεταγλωττίσεις την εφαρμογή και να εκτελέσεις τις δοκιμές JUnit, τρέξε `mvn -B test` από τον ίδιο φάκελο.

Το [Build](.github/workflows/build.yml) εκτελεί την ίδια εντολή με Temurin 17 σε κάθε pull request προς `main`, `dev`, `core/**` ή `test`, καθώς και σε κάθε push στο `test`. Μπορείς επίσης να το ξεκινήσεις χειροκίνητα από το GitHub Actions. Αν αποτύχουν δοκιμές, οι αναφορές τους διατηρούνται για 7 ημέρες στο `surefire-reports` της εκτέλεσης.

Για τις ρυθμίσεις του mock server, χρησιμοποίησε το [.env.example](.env.example) ως πρότυπο για το τοπικό `.env`.

Οι εκκρεμότητες του έργου καταγράφονται στα [Issues](https://github.com/jasonj458/tuc-lines/issues).
