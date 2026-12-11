package gr.tuc.tuclines.model.network;

import java.math.BigDecimal;

public class Port {

    private final String portCode;
    private String name;
    private String location;
    private BigDecimal portFee;

    public Port() {
        this(null, null, null, null);
    }

    public Port(String portCode, String name, String location, BigDecimal portFee) {
        this.portCode = portCode;
        this.name = name;
        this.location = location;
        this.portFee = portFee;
    }

    public String getPortCode() {
        return portCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public BigDecimal getPortFee() {
        return portFee;
    }

    public void setPortFee(BigDecimal portFee) {
        this.portFee = portFee;
    }
}
