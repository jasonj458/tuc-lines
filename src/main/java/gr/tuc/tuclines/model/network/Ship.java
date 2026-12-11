package gr.tuc.tuclines.model.network;

import java.time.Duration;

public class Ship {

    private final String shipId;
    private String name;
    private Duration gettingReadyTime;

    public Ship(String shipId, String name, Duration gettingReadyTime) {
        this.shipId = shipId;
        this.name = name;
        this.gettingReadyTime = gettingReadyTime;
    }

    public String getShipId() {
        return shipId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Duration getGettingReadyTime() {
        return gettingReadyTime;
    }

    public void setGettingReadyTime(Duration gettingReadyTime) {
        this.gettingReadyTime = gettingReadyTime;
    }
}
