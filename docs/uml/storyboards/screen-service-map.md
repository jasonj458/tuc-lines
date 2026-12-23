# Storyboards 7.1–7.13: Οθόνη → Service

Αντιστοίχιση των GUI storyboards της Φάσης ΙΙ στις κλήσεις service, ώστε το GUI (G1) να γνωρίζει ποιο συμβόλαιο καλεί κάθε οθόνη. Οι ονομασίες services ευθυγραμμίζονται με τα συμβόλαια F1.2 (`InventoryService`, `PricingService`, `BookingService`, `PaymentService`) όπου υπάρχουν.

Οι Swing controllers καλούν τα συμβόλαια υπηρεσιών. Ο `BookingController` και ο `MyBookingsController` ζητούν πληρωμές ή επιστροφές μέσω του `BookingService`, που επικοινωνεί με τον πάροχο.

| Storyboard | UC | Οθόνη | Κλήση και ευθύνη |
| --- | --- | --- | --- |
| 7.1 | UC-05 | Εγγραφή | `AccountService.register` για εγγραφή λογαριασμού. |
| 7.2 | UC-06 | Σύνδεση | `AccountService.login` για ταυτοποίηση και ανάκτηση ρόλου. |
| 7.3 | UC-07 | Αναζήτηση | `TripSearchService.findTripCodes` με λιμάνια και ημερομηνία, μετά `InventoryService.availability` ανά κωδικό για επιβάτες και οχήματα. |
| 7.4 | UC-01 | Νέα κράτηση | Η `BookingService.createBooking` επιστρέφει την προσφορά και δεσμεύει τις θέσεις. Η `resumePending` συνεχίζει υπάρχουσα προσωρινή κράτηση του πελάτη, ενώ η `abandonPendingBooking` αποδεσμεύει τη δέσμευση κατά την επιστροφή. |
| 7.5 | UC-10 | Πληρωμή και έκδοση | `BookingService.confirmBooking` με το κλειδωμένο ποσό και `BookingService.reconcileBookingPayment` αν προκύψει αβέβαιη συναλλαγή. Η υπηρεσία ελέγχει τη λήξη και χρεώνει πριν από την έκδοση. |
| 7.6 | UC-04 | Οι κρατήσεις μου | `BookingQueryService.myBookings` και `myTickets` για την επιλεγμένη κράτηση του συνδεδεμένου χρήστη. |
| 7.7 | UC-03 | Τροποποίηση | Επιλογή εισιτηρίου από `myTickets` και μετάβαση στη ροή αλλαγής κατηγορίας ή ονόματος. |
| 7.8 | UC-17 | Αλλαγή κατηγορίας | `BookingService.quoteCategoryChange` / `quotePassengerCategoryChange` για προεπισκόπηση διαφοράς χωρίς χρέωση. |
| 7.9 | UC-28 | Διαφορά τιμής | Υποβάλλεται το `PriceDifference` που αποδέχτηκε ο πελάτης στο `BookingService.changeCategory` / `changePassengerCategory`. Αν επιστραφεί `PRICE_CHANGED`, δείχνουμε νέα προσφορά για επιβεβαίωση. |
| 7.10 | UC-18 | Διόρθωση ονόματος | `BookingService.renamePassenger` για εισιτήριο επιβάτη. |
| 7.11 | UC-08 | Ακύρωση | Η `BookingService.previewCancellation` δίνει τα εισιτήρια και τα ποσά επιστροφής, παρακράτησης και τυχόν χρέωσης. Η `cancelBooking` ελέγχει ξανά την αποδεκτή προεπισκόπηση πριν εκτελέσει τη συναλλαγή. |
| 7.12 | UC-02 | Προφίλ | `AccountService.profile`, `updateProfile`, `changePassword`, `savePaymentMethod` και `removePaymentMethod` για προφίλ και μεθόδους πληρωμής. |
| 7.13 | UC-09 | Ιστορικό ειδοποιήσεων | `NotificationQueryService.myNotifications` για ανάγνωση ιστορικού. Το `notification.NotificationChannel` αφορά αποστολή. |

## Διαχείριση και λιμένας

| Απαίτηση | Οθόνη | Κλήση |
| --- | --- | --- |
| FR-41 | Αναφορές & Εκκρεμότητες | Η `ReportingService.generate` εφαρμόζει περίοδο και κωδικό δρομολογίου. Η `ReportingService.export` αποθηκεύει την επιλεγμένη καρτέλα. |
| FR-43 | Εκκρεμείς κλήσεις | Η `PendingCallService` εμφανίζει, επαναλαμβάνει (`retryCall`), σημειώνει ως διεκπεραιωμένη (`markResolved`) μία κλήση και επαναλαμβάνει αποτυχημένες ειδοποιήσεις (`retryFailedNotifications`). |
| FR-54 | Ακύρωση δρομολογίου | Η `TripCancellationService.cancel` ακυρώνει το δρομολόγιο και εκκινεί τις επιστροφές πελατών και πρακτορείων. |
| UC-19 / FR-51 | Έγκριση αναχώρησης | Ο διαχειριστής επιλέγει δρομολόγιο από την Πληρότητα. Η `PortOperationsService.approveDeparture` ελέγχει τον ρόλο, τον απόπλου και την κατάσταση του δρομολογίου. |
| UC-11 / FR-49 | Προσωπικό λιμένα (`PortOperationsPanel`) | Η `PortOperationsService` εκτελεί `checkIn`, `temporaryExit`, `reenter`, `depart` και `arrive` για το λιμάνι του υπαλλήλου (`assignedPortCode`). |
| FR-55 | Στόλος, Τιμοκατάλογοι & Ρυθμίσεις (`FleetAdministrationPanel`) | Η `FleetAdministrationService` υποστηρίζει `overview`, `createShip`/`saveShip`/`deleteShip`, `assignShip`, `createTariff`/`saveTariff`/`deleteTariff`, `updatePortFee` και `updateSystemConfig`. |
| FR-35..37 | Προσομοίωση (`SimulationPanel`) | Ο `SimulationController` καλεί τον `SimulationRunner` (`listScenarios`, `start`, `step`, `reset`, `setAgencyPriority`). |

## Κύκλος ζωής οθόνης Swing

- Κατά το άνοιγμα, κρατάμε τον ίδιο προσαρμογέα `EdtTripStatusListener` για `attach` και `detach`.
- Οι προσαρμογείς χρησιμοποιούν `SwingUtilities.invokeLater` και για συμβάντα από το EDT, ώστε να διατηρείται η σειρά της ουράς.
- Κατά το κλείσιμο στο EDT καλούμε `detach` και μετά `close` για να αγνοηθούν εκκρεμή συμβάντα.
- Η δικτυακή επικοινωνία και οι χρονοβόρες κλήσεις εκτελούνται εκτός EDT. Η ενημέρωση των Swing components γίνεται στο EDT.
- Κατά την αλλαγή κατάστασης δρομολογίου, η αναζήτηση ειδοποιεί τον χρήστη να επαναλάβει την αναζήτηση για ενημερωμένα αποτελέσματα.
