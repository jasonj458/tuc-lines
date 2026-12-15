package gr.tuc.tuclines.model.users;

import java.math.BigDecimal;
import java.util.Objects;

public class Agency {

    private final String agencyCode;
    private String name;
    private String taxId;
    private String agencyServiceCode;
    private BigDecimal commissionRate;
    private Boolean isActive;
    private final AgencyWallet wallet;

    public Agency(String agencyCode, String name, String taxId, String agencyServiceCode,
            BigDecimal commissionRate, Boolean isActive, AgencyWallet wallet) {
        this.agencyCode = Objects.requireNonNull(agencyCode, "agencyCode");
        this.name = name;
        this.taxId = taxId;
        this.agencyServiceCode = agencyServiceCode;
        this.commissionRate = commissionRate;
        this.isActive = isActive;
        this.wallet = Objects.requireNonNull(wallet, "wallet");
        synchronized (UserAssociations.LOCK) {
            Agency owner = wallet.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalArgumentException("wallet already belongs to another agency");
            }
            wallet.setOwner(this);
        }
    }

    public String getAgencyCode() {
        return agencyCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getTaxId() {
        return taxId;
    }

    public void setTaxId(String taxId) {
        this.taxId = taxId;
    }

    public String getAgencyServiceCode() {
        return agencyServiceCode;
    }

    public void setAgencyServiceCode(String agencyServiceCode) {
        this.agencyServiceCode = agencyServiceCode;
    }

    public BigDecimal getCommissionRate() {
        return commissionRate;
    }

    public void setCommissionRate(BigDecimal commissionRate) {
        this.commissionRate = commissionRate;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public AgencyWallet getWallet() {
        return wallet;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        Agency agency = (Agency) o;
        return agencyCode.equals(agency.agencyCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(agencyCode);
    }
}
