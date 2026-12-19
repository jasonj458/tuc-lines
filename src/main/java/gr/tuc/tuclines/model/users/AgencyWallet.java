package gr.tuc.tuclines.model.users;

import java.math.BigDecimal;

public class AgencyWallet {

    private BigDecimal currentDebt;
    private BigDecimal creditLimit;
    private Agency owner;

    public AgencyWallet(BigDecimal currentDebt, BigDecimal creditLimit) {
        this.currentDebt = currentDebt;
        this.creditLimit = creditLimit;
    }

    public BigDecimal getCurrentDebt() {
        return currentDebt;
    }

    public void setCurrentDebt(BigDecimal currentDebt) {
        this.currentDebt = currentDebt;
    }

    public BigDecimal getCreditLimit() {
        return creditLimit;
    }

    public void setCreditLimit(BigDecimal creditLimit) {
        this.creditLimit = creditLimit;
    }

    /** Package-private ownership state; access is guarded by {@link UserAssociations#LOCK}. */
    Agency getOwner() {
        return owner;
    }

    void setOwner(Agency owner) {
        this.owner = owner;
    }
}
