package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.util.Require;

import java.time.LocalDateTime;

/**
 * Ένα δελτίο καιρού για ένα λιμάνι, ανεξάρτητα από τον πάροχο (MeteoSub ή ΕΜΥ).
 *
 * <p>Το δελτίο δεν αλλάζει μετά την έκδοσή του: μια διόρθωση έρχεται ως νέο δελτίο
 * που δείχνει το παλιό μέσω {@link #getSupersedes()}.</p>
 */
public class WeatherBulletin {

    private final String bulletinId;
    private final String portCode;
    private final LocalDateTime issuedAt;
    private final WeatherBulletinKind kind;
    private final LocalDateTime validFrom;
    private final LocalDateTime validTo;
    /** [0..1]: 0-12 στην πρόγνωση ανέμου, {@code null} στην απαγόρευση. */
    private final Integer windBeaufort;
    /** [0..1]: το δελτίο που αντικαθιστά, ή {@code null}. */
    private final String supersedes;

    public WeatherBulletin(String bulletinId, String portCode, LocalDateTime issuedAt, WeatherBulletinKind kind,
            LocalDateTime validFrom, LocalDateTime validTo, Integer windBeaufort, String supersedes) {
        this.bulletinId = Require.text(bulletinId, "bulletinId");
        this.portCode = Require.text(portCode, "portCode");
        this.issuedAt = Require.present(issuedAt, "issuedAt");
        this.kind = Require.present(kind, "kind");
        this.validFrom = Require.present(validFrom, "validFrom");
        this.validTo = Require.present(validTo, "validTo");
        this.windBeaufort = windBeaufort;
        this.supersedes = supersedes;
        if (validFrom.isAfter(validTo)) {
            throw new IllegalArgumentException("validFrom μετά το validTo: " + validFrom + " / " + validTo);
        }
        checkWind(kind, windBeaufort);
    }

    /** Η πρόγνωση έχει πάντα ένταση 0-12 Beaufort, η απαγόρευση δεν έχει καμία. */
    private static void checkWind(WeatherBulletinKind kind, Integer windBeaufort) {
        if (kind == WeatherBulletinKind.SAILING_BAN && windBeaufort != null) {
            throw new IllegalArgumentException("Η απαγόρευση απόπλου δεν έχει windBeaufort");
        }
        if (kind == WeatherBulletinKind.WIND_FORECAST
                && (windBeaufort == null || windBeaufort < 0 || windBeaufort > 12)) {
            throw new IllegalArgumentException("windBeaufort εκτός 0-12: " + windBeaufort);
        }
    }

    public String getBulletinId() {
        return bulletinId;
    }

    public String getPortCode() {
        return portCode;
    }

    public LocalDateTime getIssuedAt() {
        return issuedAt;
    }

    public WeatherBulletinKind getKind() {
        return kind;
    }

    public LocalDateTime getValidFrom() {
        return validFrom;
    }

    public LocalDateTime getValidTo() {
        return validTo;
    }

    public Integer getWindBeaufort() {
        return windBeaufort;
    }

    public String getSupersedes() {
        return supersedes;
    }

    /** {@code true} όταν το δελτίο είναι απαγόρευση απόπλου. */
    public boolean isSailingBan() {
        return kind == WeatherBulletinKind.SAILING_BAN;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        WeatherBulletin other = (WeatherBulletin) o;
        return bulletinId.equals(other.bulletinId);
    }

    @Override
    public int hashCode() {
        return bulletinId.hashCode();
    }
}
