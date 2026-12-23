# Μοτίβα σχεδίασης

Η εκφώνηση (E σ. 4–5) ζητά κάθε μοτίβο να λύνει πραγματικό πρόβλημα του TUC Lines. Ο πίνακας συνδέει το μοτίβο με το πρόβλημα, το πακέτο και το εργαστήριο αναφοράς στο [course-code](../course-code).

Για κάθε μοτίβο η αναφορά της Φάσης ΙΙΙ περιέχει:

- **(α)** ποιο πρόβλημα του συστήματος λύνει,
- **(β)** τις κλάσεις που συμμετέχουν και το απόσπασμα του class diagram,
- **(γ)** τι θα άλλαζε στον κώδικα αν το μοτίβο δεν είχε εφαρμοστεί.

| Μοτίβο | Πρόβλημα που λύνει στο TUC Lines | Πακέτο | Εργαστήριο |
| --- | --- | --- | --- |
| MVC | Διαχωρίζει τα δεδομένα κρατήσεων/δρομολογίων από τις φόρμες Swing και τη ροή ελέγχου, ώστε οι αλλαγές στο UI να μην επηρεάζουν τη λογική του πεδίου. | `model`, `view`, `controller` | 3–4 |
| Singleton | GUI, λήξεις κρατήσεων, πληρωμές και προσομοίωση βλέπουν το ίδιο «τώρα» μέσω του `SystemClock` χωρίς ασυμφωνίες μεταξύ πραγματικού και προσομοιωμένου χρόνου. | `simulation` (`SystemClock`) | 5 |
| Factory | Η `MockServices.connect` δημιουργεί τους adapters πάνω σε κοινό client και επιλέγει `MeteoSubWeatherAdapter` ή `HnmsWeatherAdapter` από τη ρύθμιση του παρόχου. Το `AppContext` δέχεται τα ίδια συμβόλαια και για τοπικές δοκιμές. | `integration` | 5 |
| DAO | Κρύβει τον τρόπο αποθήκευσης (in-memory για γρήγορες δοκιμές, JSON αρχεία για μόνιμη διατήρηση) πίσω από ενιαία συμβόλαια πρόσβασης δεδομένων. | `interfaces`, `dao/memory`, `dao/json` | 6 |
| Abstract Factory | Παρέχει ενιαία οικογένεια συμβατών DAO (`InMemoryDAOFactory` ή `JsonDAOFactory`) ώστε όλη η εφαρμογή να αλλάζει αποθήκευση από ένα μόνο σημείο. | `interfaces` (`DAOFactory`), `dao/memory`, `dao/json` | 6 |
| Strategy | Επιτρέπει την εναλλαγή κανόνων εκπτώσεων, επιστροφών χρημάτων, καιρικών αποκλεισμών και προτεραιότητας πρακτορείων χωρίς τροποποίηση των υπηρεσιών. | `policy` (`DiscountPolicy`, `RefundPolicy`, `StandardRefundPolicy`, `FullRefundPolicy`, `WeatherPolicy`, `StandardWeatherPolicy`, `RequestPriorityPolicy`, `ArrivalOrderPolicy`, `SettlementsFirstPolicy`) | 7 |
| Chain of Responsibility | Περνά τα στοιχεία του αιτήματος πρακτορείου από κοινή αλυσίδα ελέγχων, όπως έγκυρο πρακτορείο, κατοχή κράτησης, διαθεσιμότητα και πιστωτικό όριο, και επιστρέφει τον πρώτο λόγο απόρριψης. | `validation` (`AgencyRequestChain`, `RequestCheck`) | 7 |
| Prototype | Η `Route.tripPrototype` σχηματίζει πρότυπο με ώρα, διάρκεια και πλοίο. Ο `TimetableGenerator` χρησιμοποιεί `Trip.copyFor` για κάθε ημέρα εκτέλεσης. Κάθε αντίγραφο ξεκινά σε κατάσταση `SCHEDULED` με τον δικό του κωδικό. | `model/network`, `service` (`TimetableGenerator`) | 8 |
| Builder | Συνθέτει βήμα-βήμα σύνθετες κρατήσεις πελατών (`CustomerBookingBuilder`) και πρακτορείων (`AgencyBookingBuilder`), επιβάλλοντας τους κανόνες πριν τη δημιουργία. | `service/builder` | 8 |
| Bridge ή Adapter | Μεταφράζει τα πρωτόκολλα των εξωτερικών υπηρεσιών (PelagosPay, ErmisGate, MeteoSub, ΕΜΥ, πρακτορεία, σενάρια προσομοίωσης) στα εσωτερικά συμβόλαια της εφαρμογής. | `integration` (`MockPaymentGateway`, `MeteoSubWeatherAdapter`, `HnmsWeatherAdapter`, `MockAgencyAdapter`, `MockScenarioAdapter`, `MockSalesEventSender`) | — |
| Observer | Ενημερώνει αυτόματα τους επιβάτες, τα πρακτορεία, το UI αναζήτησης και τη βάση JSON όταν αλλάζει η κατάσταση ενός δρομολογίου (ενώ μετατοπίσεις ώρας σε ήδη `DELAYED` δρομολόγιο ειδοποιούνται ρητά μέσω `TripNotifier`). | `notification` (`TripNotifier`), `model/network` (`Trip`, `TripStatusEvents`), `controller` (`EdtTripStatusListener`), `dao/json` (`JsonTripDAO`) | — |
