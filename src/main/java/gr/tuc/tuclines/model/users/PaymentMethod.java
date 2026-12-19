package gr.tuc.tuclines.model.users;

import java.util.Objects;

public class PaymentMethod {

    private final PaymentMethodType methodType;
    private String details;
    private Boolean isDefault;
    private Customer owner;

    public PaymentMethod(PaymentMethodType methodType, String details, Boolean isDefault) {
        this.methodType = Objects.requireNonNull(methodType, "methodType");
        this.details = details;
        this.isDefault = isDefault;
    }

    public PaymentMethodType getMethodType() {
        return methodType;
    }

    public String getDetails() {
        return details;
    }

    public void setDetails(String details) {
        this.details = details;
    }

    public Boolean getIsDefault() {
        return isDefault;
    }

    public void setIsDefault(Boolean isDefault) {
        this.isDefault = isDefault;
    }

    /** Moves this method to another customer atomically, without leaving it unowned. */
    public void moveTo(Customer newOwner) {
        Objects.requireNonNull(newOwner, "newOwner");
        synchronized (UserAssociations.LOCK) {
            if (owner == newOwner) {
                return;
            }
            if (owner != null) {
                owner.detachPaymentMethod(this);
            }
            owner = null;
            newOwner.addPaymentMethod(this);
        }
    }

    /** Package-private ownership state; access is guarded by {@link UserAssociations#LOCK}. */
    Customer getOwner() {
        return owner;
    }

    void setOwner(Customer owner) {
        this.owner = owner;
    }
}
