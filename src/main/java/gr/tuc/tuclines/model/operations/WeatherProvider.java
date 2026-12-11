package gr.tuc.tuclines.model.operations;

/**
 * Πάροχοι καιρού. Τον ενεργό πάροχο τον επιλέγει ο διαχειριστής.
 * Αρχική τιμή από το TUC_WEATHER_PROVIDER του .env.
 */
public enum WeatherProvider {
    /** MeteoSub: JSON, ημερομηνίες ISO. */
    METEOSUB,
    /** ΕΜΥ: XML με ελληνικές ετικέτες, ημερομηνίες dd/MM/yyyy HH:mm. */
    HNMS
}
