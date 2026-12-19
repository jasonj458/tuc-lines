package gr.tuc.tuclines.model.users;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.OperationsAssociations;

public class Agency {

    private final String agencyCode;
    private String name;
    private String taxId;
    private String agencyServiceCode;
    private BigDecimal commissionRate;
    private Boolean isActive;
    private final AgencyWallet wallet;
    private final List<AgencyRequest> requests = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();
    private final List<Notification> notifications = new ArrayList<>();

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

    public List<AgencyRequest> getRequests() {
        synchronized (UserAssociations.LOCK) {
            return List.copyOf(requests);
        }
    }

    public void addRequest(AgencyRequest request) {
        Objects.requireNonNull(request, "request");
        synchronized (UserAssociations.LOCK) {
            Agency owner = request.getAgency();
            if (owner != null && owner != this) {
                throw new IllegalArgumentException("request belongs to a different agency");
            }
            for (int i = 0; i < requests.size(); i++) {
                AgencyRequest registered = requests.get(i);
                if (registered == request) {
                    return;
                }
                if (registered.equals(request)) {
                    registered.setAgency(null);
                    requests.set(i, request);
                    request.setAgency(this);
                    return;
                }
            }
            request.setAgency(this);
            requests.add(request);
        }
    }

    /** Removes the exact request instance without clearing its agency link, for atomic moves. */
    void detachRequest(AgencyRequest request) {
        synchronized (UserAssociations.LOCK) {
            for (int i = 0; i < requests.size(); i++) {
                if (requests.get(i) == request) {
                    requests.remove(i);
                    return;
                }
            }
        }
    }

    public void removeRequest(AgencyRequest request) {
        if (request == null) {
            return;
        }
        synchronized (UserAssociations.LOCK) {
            for (int i = 0; i < requests.size(); i++) {
                if (requests.get(i) == request) {
                    requests.remove(i);
                    request.setAgency(null);
                    return;
                }
            }
        }
    }

    public List<Booking> getBookings() {
        synchronized (UserAssociations.LOCK) {
            return List.copyOf(bookings);
        }
    }

    public void addBooking(Booking booking) {
        Objects.requireNonNull(booking, "booking");
        synchronized (UserAssociations.LOCK) {
            for (Booking existing : bookings) {
                if (existing == booking) {
                    return;
                }
            }
            booking.assignAgency(this);
            bookings.add(booking);
        }
    }

    /** Removes the exact booking without clearing ownership, for atomic transfers. */
    public void detachBooking(Booking booking) {
        synchronized (UserAssociations.LOCK) {
            bookings.removeIf(existing -> existing == booking);
        }
    }

    public void removeBooking(Booking booking) {
        if (booking == null) {
            return;
        }
        synchronized (UserAssociations.LOCK) {
            for (int i = 0; i < bookings.size(); i++) {
                if (bookings.get(i) == booking) {
                    bookings.remove(i);
                    booking.assignAgency(null);
                    return;
                }
            }
        }
    }

    public List<Notification> getNotifications() {
        synchronized (OperationsAssociations.LOCK) {
            return List.copyOf(notifications);
        }
    }

    public void addNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            notification.setAgency(this);
        }
    }

    public void detachNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (notification.getAgency() == this) {
                notification.setAgency(null);
            } else {
                notifications.remove(notification);
            }
        }
    }

    /** Called by {@link Notification#setAgency(Agency)} to keep the back-reference in sync. */
    public void attachNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (!notifications.contains(notification)) {
                notifications.add(notification);
            }
        }
    }

    /** Called by {@link Notification#setAgency(Agency)} when the link moves elsewhere. */
    public void forgetNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            notifications.remove(notification);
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
        Agency agency = (Agency) o;
        return agencyCode.equals(agency.agencyCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(agencyCode);
    }
}
