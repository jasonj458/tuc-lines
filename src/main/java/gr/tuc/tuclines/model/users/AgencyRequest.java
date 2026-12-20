package gr.tuc.tuclines.model.users;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.Booking;

public class AgencyRequest {

    private final String requestId;
    private AgencyRequestType requestType;
    private BigDecimal priorityScore;
    private LocalDateTime receivedAt;
    private AgencyRequestStatus status;
    private volatile Agency agency;
    private Booking booking;
    private AgencyRequestDetails details;

    public AgencyRequest(String requestId, AgencyRequestType requestType, BigDecimal priorityScore,
            LocalDateTime receivedAt, AgencyRequestStatus status) {
        this.requestId = Objects.requireNonNull(requestId, "requestId");
        this.requestType = requestType;
        this.priorityScore = priorityScore;
        this.receivedAt = receivedAt;
        this.status = status;
    }

    public String getRequestId() {
        return requestId;
    }

    public AgencyRequestType getRequestType() {
        return requestType;
    }

    public void setRequestType(AgencyRequestType requestType) {
        this.requestType = requestType;
    }

    public BigDecimal getPriorityScore() {
        return priorityScore;
    }

    public void setPriorityScore(BigDecimal priorityScore) {
        this.priorityScore = priorityScore;
    }

    public LocalDateTime getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(LocalDateTime receivedAt) {
        this.receivedAt = receivedAt;
    }

    public AgencyRequestStatus getStatus() {
        return status;
    }

    public void setStatus(AgencyRequestStatus status) {
        this.status = status;
    }

    public Agency getAgency() {
        return agency;
    }

    /**
     * Moves this request to another agency atomically, without leaving it unowned or duplicated.
     */
    public void moveTo(Agency newAgency) {
        Objects.requireNonNull(newAgency, "newAgency");
        synchronized (UserAssociations.LOCK) {
            if (agency == newAgency) {
                return;
            }
            if (agency != null) {
                agency.detachRequest(this);
            }
            agency = null;
            newAgency.addRequest(this);
        }
    }

    /** Package-private hook used by {@link Agency} while holding {@link UserAssociations#LOCK}. */
    void setAgency(Agency newAgency) {
        agency = newAgency;
    }

    /** Detaches from the current agency under the shared lock, for DAO delete/replace. */
    public void moveToDetached() {
        synchronized (UserAssociations.LOCK) {
            Agency oldAgency = agency;
            agency = null;
            if (oldAgency != null) {
                oldAgency.detachRequest(this);
            }
        }
    }


    public Booking getBooking() {
        return booking;
    }

    public void setBooking(Booking booking) {
        this.booking = booking;
    }

    /** Το περιεχόμενο του αιτήματος (θέσεις, επιβάτες, ποσό), ή {@code null} αν δεν έχει δοθεί. */
    public AgencyRequestDetails getDetails() {
        return details;
    }

    public void setDetails(AgencyRequestDetails details) {
        this.details = details;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        AgencyRequest that = (AgencyRequest) o;
        return requestId.equals(that.requestId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(requestId);
    }
}
