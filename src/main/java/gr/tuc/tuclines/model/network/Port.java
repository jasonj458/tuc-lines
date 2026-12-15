package gr.tuc.tuclines.model.network;

import java.math.BigDecimal;
import java.util.Objects;

public class Port {

    private final String portCode;
    private String name;
    private String location;
    private BigDecimal portFee;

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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Port port = (Port) o;
        return portCode != null && Objects.equals(portCode, port.portCode);
    }

    @Override
    public int hashCode() {
        return portCode == null ? System.identityHashCode(this) : Objects.hash(portCode);
    }
}
