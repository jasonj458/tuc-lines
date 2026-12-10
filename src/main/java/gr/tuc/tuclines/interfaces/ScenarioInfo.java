package gr.tuc.tuclines.interfaces;

import java.util.Objects;

/**
 * Ένα διαθέσιμο σενάριο του mock server.
 *
 * @param id          το αναγνωριστικό που δέχεται το {@code setSession}
 * @param description η περιγραφή για το GUI, ή κενό αν ο server δεν δίνει
 */
public record ScenarioInfo(String id, String description) {

    public ScenarioInfo {
        Objects.requireNonNull(id, "id");
        description = description == null ? "" : description;
    }
}
