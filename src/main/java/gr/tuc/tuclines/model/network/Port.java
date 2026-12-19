package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.model.operations.OperationsAssociations;
import gr.tuc.tuclines.model.operations.WeatherBulletin;
import gr.tuc.tuclines.util.Require;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class Port {

    private final String portCode;
    private String name;
    private String location;
    private BigDecimal portFee;
    private final List<WeatherBulletin> weatherBulletins = new ArrayList<>();

    public Port(String portCode, String name, String location, BigDecimal portFee) {
        this.portCode = Require.text(portCode, "portCode");
        this.name = Require.text(name, "name");
        this.location = Require.text(location, "location");
        this.portFee = Require.present(portFee, "portFee");
    }

    public String getPortCode() {
        return portCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Require.text(name, "name");
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = Require.text(location, "location");
    }

    public BigDecimal getPortFee() {
        return portFee;
    }

    public void setPortFee(BigDecimal portFee) {
        this.portFee = Require.present(portFee, "portFee");
    }

    public List<WeatherBulletin> getWeatherBulletins() {
        synchronized (OperationsAssociations.LOCK) {
            return List.copyOf(weatherBulletins);
        }
    }

    /** Κρατά και τις δύο πλευρές της σχέσης Port 1 -- 0..* WeatherBulletin. */
    public void addWeatherBulletin(WeatherBulletin bulletin) {
        if (bulletin == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            bulletin.setPort(this);
        }
    }

    /** Αφαιρεί το δελτίο μόνο αν ανήκει σε αυτό το λιμάνι. Ένα δελτίο άλλου λιμανιού αγνοείται. */
    public void removeWeatherBulletin(WeatherBulletin bulletin) {
        if (bulletin == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (this.equals(bulletin.getPort())) {      // equals: δύο αντικείμενα με τον ίδιο portCode είναι το ίδιο λιμάνι
                bulletin.setPort(null);
            }
        }
    }

    /** Εσωτερική μέθοδος για το {@link WeatherBulletin#setPort(Port)}. */
    public void attachWeatherBulletin(WeatherBulletin bulletin) {
        if (bulletin == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (!weatherBulletins.contains(bulletin)) {
                weatherBulletins.add(bulletin);
            }
        }
    }

    /** Εσωτερική μέθοδος για το {@link WeatherBulletin#setPort(Port)}. */
    public void forgetWeatherBulletin(WeatherBulletin bulletin) {
        if (bulletin == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            weatherBulletins.remove(bulletin);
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
        Port port = (Port) o;
        return portCode.equals(port.portCode);
    }

    @Override
    public int hashCode() {
        return portCode.hashCode();
    }
}
