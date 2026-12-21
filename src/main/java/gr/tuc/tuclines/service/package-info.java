/**
 * Επιχειρηματική λογική: κρατήσεις, τιμολόγηση, επιστροφές, έλεγχοι αιτημάτων (π.χ. Strategy, Chain of Responsibility, Factory, Builder).
 *
 * <p>Τα contracts των υπηρεσιών κρατήσεων βρίσκονται στο {@code gr.tuc.tuclines.interfaces}
 * και οι δοκιμαστικές / offline υλοποιήσεις στο {@code gr.tuc.tuclines.service.stub}. Οι πραγματικές
 * υλοποιήσεις είναι εδώ: {@link gr.tuc.tuclines.service.TripInventoryService} (απόθεμα θέσεων),
 * {@link gr.tuc.tuclines.service.TariffPricingService} (τιμολόγηση),
 * {@link gr.tuc.tuclines.service.BookingLifecycleService} (κύκλος ζωής κράτησης),
 * {@link gr.tuc.tuclines.service.WeatherDisruptionService} (εφαρμογή δελτίων καιρού),
 * {@link gr.tuc.tuclines.service.AccountServiceImpl} (λογαριασμοί) και {@link gr.tuc.tuclines.service.NotificationQueryServiceImpl} (ιστορικό ειδοποιήσεων).</p>
 */
package gr.tuc.tuclines.service;
