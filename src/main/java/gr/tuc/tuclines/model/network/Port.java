package gr.tuc.tuclines.model.network;

import gr.tuc.tuclines.util.Require;

import java.math.BigDecimal;

public class Port {

    private final String portCode;
    private String name;
    private String location;
    private BigDecimal portFee;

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
