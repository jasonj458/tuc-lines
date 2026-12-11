package gr.tuc.tuclines.model.operations;

/**
 * Κανάλια ειδοποίησης. Η εκφώνηση ορίζει email, SMS και in-app.
 * Καμία ειδοποίηση δεν στέλνεται πραγματικά: καταγράφεται και εμφανίζεται στο GUI.
 */
public enum ChannelType {
    EMAIL,
    SMS,
    IN_APP
}
