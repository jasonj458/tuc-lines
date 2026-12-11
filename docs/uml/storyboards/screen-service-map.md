# Storyboards 7.1–7.13: Οθόνη → Service

Αντιστοίχιση των GUI storyboards της Φάσης ΙΙ στις κλήσεις service, ώστε το GUI (G1) να γνωρίζει ποιο συμβόλαιο καλεί κάθε οθόνη. Οι ονομασίες services ευθυγραμμίζονται με τα συμβόλαια F1.2 (`InventoryService`, `PricingService`, `BookingService`, `PaymentService`) όπου υπάρχουν.

> Σημείωση: τα συμβόλαια F1.2 ορίζονται στο branch `feat/f1.2-interfaces-services-reservations-pricing-payments` (πακέτο `gr.tuc.tuclines.interfaces`). Σε οθόνες που δεν υπάρχει αντίστοιχο συμβόλαιο στο παρόν branch, σημειώνεται `TBD`.

| Storyboard | UC | Οθόνη / Ροή | Κύριο service που καλεί | Σημειώσεις |
| --- | --- | --- | --- | --- |
| 7.1 | UC-05 | Δημιουργία λογαριασμού | TBD (Account/Registration service) | Δεν υπάρχει συμβόλαιο λογαριασμού στο F1.2· θα συνδεθεί όταν οριστεί. |
| 7.2 | UC-06 | Σύνδεση χρήστη | TBD (Auth/Account service) | Έλεγχος διαπιστευτηρίων/ρόλου· δεν υπάρχει συμβόλαιο στο F1.2. |
| 7.3 | UC-07 | Αναζήτηση δρομολογίων | `InventoryService` | Αναζήτηση διαθεσιμότητας/δρομολογίων ανά λιμάνια, ημερομηνία, επιβάτες/οχήματα. |
| 7.4 | UC-01 | Κράτηση και αγορά εισιτηρίων (στοιχεία/επιλογές/σύνοψη) | `InventoryService`, `PricingService`, `BookingService` | `InventoryService` για έλεγχο διαθεσιμότητας, `PricingService` για quote/κλείδωμα τιμής, `BookingService` για δημιουργία/δέσμευση (hold/pending). |
| 7.5 | UC-10 | Πληρωμή και έκδοση εισιτηρίων | `PaymentService`, `BookingService` | `PaymentService` για χρέωση, `BookingService` για επιβεβαίωση/έκδοση μετά από επιτυχή πληρωμή. |
| 7.6 | UC-04 | Προβολή κρατήσεων και εισιτηρίων | `BookingService` | Ανάκτηση κρατήσεων/εισιτηρίων κατόχου (summary/details). |
| 7.7 | UC-03 | Τροποποίηση κράτησης | `BookingService`, `PricingService`, `PaymentService` | `BookingService` για τροποποίηση, `PricingService` για επανυπολογισμό, `PaymentService` όταν προκύπτει διαφορά χρέωσης/επιστροφής. |
| 7.8 | UC-17 | Αλλαγή κατηγορίας | `BookingService`, `PricingService`, `PaymentService` | Ειδική περίπτωση τροποποίησης (UC-03): αλλαγή κατηγορίας θέσης/εισιτηρίου με υπολογισμό διαφοράς. |
| 7.9 | UC-28 | Πληρωμή διαφοράς | `PaymentService`, `BookingService` | Χρέωση διαφοράς μέσω `PaymentService` και ενημέρωση/επιβεβαίωση κράτησης μέσω `BookingService`. |
| 7.10 | UC-18 | Αλλαγή ονόματος επιβάτη | `BookingService` | Τροποποίηση στοιχείων επιβάτη στην κράτηση· πληρωμή μόνο αν η πολιτική το απαιτεί (τότε `PaymentService`). |
| 7.11 | UC-08 | Ακύρωση κράτησης | `BookingService`, `PaymentService` | `BookingService` για quote/εκτέλεση ακύρωσης, `PaymentService` για επιστροφή (refund) όταν προβλέπεται. |
| 7.12 | UC-02 | Διαχείριση προφίλ | TBD (Account/Profile service) | Διαχείριση στοιχείων προφίλ/μεθόδων πληρωμής· εκτός F1.2 service contracts. |
| 7.13 | UC-09 | Προβολή ιστορικού ειδοποιήσεων | TBD (Notification service/query) | Ανάγνωση ιστορικού ειδοποιήσεων· σχετίζεται με πακέτο `notification`/Observer, αλλά δεν υπάρχει F1.2 query contract. |

## Κανόνας Observer/EDT (σχετικός με GUI)

- Οι οθόνες που εμφανίζουν κατάσταση δρομολογίου/κράτησης εγγράφονται ως `TripStatusListener`/`BookingListener`.
- Οι listeners του GUI εκτελούνται στο EDT· για ειδοποιήσεις εκτός EDT χρησιμοποιούνται οι προσαρμογείς `EdtTripStatusListener` / `EdtBookingListener` (`gr.tuc.tuclines.controller`).
