package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.model.network.Port;
import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.util.Require;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Ένα δελτίο καιρού για ένα λιμάνι, ανεξάρτητα από τον πάροχο (MeteoSub ή ΕΜΥ).
 * Μια διόρθωση έρχεται ως νέο δελτίο που δείχνει το παλιό μέσω {@link #getSupersedes()}.
 */
public class WeatherBulletin {

    private final String bulletinId;
    private final String portCode;
    private final LocalDateTime issuedAt;
    private final WeatherBulletinKind kind;
    private final LocalDateTime validFrom;
    private final LocalDateTime validTo;
    private final Integer windBeaufort;
    private final String supersedes;
    private String forecastSummary;
    private Port port;                                  // Port 1 -- 0..* WeatherBulletin
    private final List<Trip> affectedTrips = new ArrayList<>(); // 0..* -- 0..*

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

    /** Πεδίο του Σχ. 8.4· προαιρετικό κείμενο περιγραφής. */
    public String getForecastSummary() {
        return forecastSummary;
    }

    public void setForecastSummary(String forecastSummary) {
        this.forecastSummary = forecastSummary;
    }

    /** {@code true} όταν το δελτίο είναι απαγόρευση απόπλου. */
    public boolean isSailingBan() {
        return kind == WeatherBulletinKind.SAILING_BAN;
    }

    /**
     * {@code true} όταν το δελτίο είναι απαγόρευση απόπλου και η στιγμή {@code now} βρίσκεται
     * μέσα στην περίοδο ισχύος του (από validFrom έως validTo, και τα δύο περιλαμβάνονται).
     * Το «τώρα» δίνεται από τον καλούντα, από το SystemClock.
     */
    public boolean isSailingBanActive(LocalDateTime now) {
        Objects.requireNonNull(now, "now");
        return isSailingBan() && !now.isBefore(validFrom) && !now.isAfter(validTo);
    }

    public LocalDateTime getBanStart() {
        return isSailingBan() ? validFrom : null;
    }

    public LocalDateTime getBanEnd() {
        return isSailingBan() ? validTo : null;
    }

    public Port getPort() {
        return port;
    }

    /** Συνδέει το δελτίο με το λιμάνι και ενημερώνει και τις δύο πλευρές. */
    public void setPort(Port port) {
        synchronized (OperationsAssociations.LOCK) {
            if (port == this.port) {
                return;
            }
            if (port != null && !port.getPortCode().equals(portCode)) {
                throw new IllegalArgumentException("port code does not match " + portCode);
            }
            if (this.port != null) {
                this.port.forgetWeatherBulletin(this);
            }
            this.port = port;
            if (port != null) {
                port.attachWeatherBulletin(this);
            }
        }
    }

    public List<Trip> getAffectedTrips() {
        synchronized (OperationsAssociations.LOCK) {
            return List.copyOf(affectedTrips);
        }
    }

    public void addAffectedTrip(Trip trip) {
        Objects.requireNonNull(trip, "trip");
        synchronized (OperationsAssociations.LOCK) {
            if (!affectedTrips.contains(trip)) {
                affectedTrips.add(trip);
            }
        }
    }

    public void removeAffectedTrip(Trip trip) {
        if (trip == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            affectedTrips.remove(trip);
        }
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
