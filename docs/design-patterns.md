# Μοτίβα σχεδίασης

Η εκφώνηση (E σ. 4–5) ζητά κάθε μοτίβο να λύνει πραγματικό πρόβλημα του TUC Lines. Ο πίνακας συνδέει το μοτίβο με το πρόβλημα, το πακέτο και το εργαστήριο αναφοράς στο [course-code](../course-code).

Για κάθε μοτίβο η αναφορά της Φάσης ΙΙΙ περιέχει:

- **(α)** ποιο πρόβλημα του συστήματος λύνει,
- **(β)** τις κλάσεις που συμμετέχουν και το απόσπασμα του class diagram,
- **(γ)** τι θα άλλαζε στον κώδικα αν το μοτίβο δεν είχε εφαρμοστεί.

<!-- TODO(human): συμπλήρωσε τη στήλη «Πρόβλημα που λύνει» για Strategy και Chain of Responsibility. -->

| Μοτίβο | Πρόβλημα που λύνει στο TUC Lines | Πακέτο | Εργαστήριο |
| --- | --- | --- | --- |
| MVC | — | `model`, `view`, `controller` | 3–4 |
| Singleton | GUI, λήξεις κρατήσεων και προσομοίωση βλέπουν το ίδιο «τώρα» μέσω του `SystemClock` | `simulation`, `service` | 5 |
| Factory | — | `service`, `notification` | 5 |
| DAO | — | `dao`, `dao/json` | 6 |
| Abstract Factory | — | `dao`, `dao/json` | 6 |
| Strategy | — | `policy` | 7 |
| Chain of Responsibility | — | `validation` | 7 |
| Prototype | — | — | 8 |
| Builder | — | `service/builder` | 8 |
| Bridge ή Adapter | — | `integration` | — |
| Observer | — | `notification` | — |
