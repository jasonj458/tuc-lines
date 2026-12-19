package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.model.network.Trip;
import gr.tuc.tuclines.model.users.Agency;
import gr.tuc.tuclines.model.users.Customer;
import gr.tuc.tuclines.util.Require;

import java.time.LocalDateTime;

/** Ειδοποίηση προς πελάτη ή πρακτορείο (Σχ. 8.4). Ο παραλήπτης είναι {xor}. */
public class Notification {

    private final String notificationId;
    private final ChannelType channel;
    private String message;
    private LocalDateTime sentAt;
    private NotificationStatus status;

    private Customer customer;  // Customer 0..1 -- 0..* Notification
    private Agency agency;      // Agency 0..1 -- 0..* Notification
    private Trip trip;          // Trip 0..1 -- 0..* Notification

    public Notification(String notificationId, ChannelType channel, String message, NotificationStatus status) {
        this.notificationId = Require.text(notificationId, "notificationId");
        this.channel = Require.present(channel, "channel");
        this.message = Require.text(message, "message");
        this.status = Require.present(status, "status");
    }

    public String getNotificationId() {
        return notificationId;
    }

    public ChannelType getChannel() {
        return channel;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = Require.text(message, "message");
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public void setStatus(NotificationStatus status) {
        this.status = Require.present(status, "status");
    }

    public Customer getCustomer() {
        return customer;
    }

    /** Ορίζει παραλήπτη· αποσυνδέει τον προηγούμενο και επιβάλλει τον xor κανόνα. */
    public void setCustomer(Customer customer) {
        synchronized (OperationsAssociations.LOCK) {
            if (customer == this.customer) {
                return;
            }
            if (this.customer != null) {
                this.customer.forgetNotification(this);
            }
            if (customer != null && agency != null) {
                agency.forgetNotification(this);
                agency = null;
            }
            this.customer = customer;
            if (customer != null) {
                customer.attachNotification(this);
            }
        }
    }

    public Agency getAgency() {
        return agency;
    }

    /** Ορίζει πρακτορείο· αποσυνδέει τον προηγούμενο παραλήπτη (xor). */
    public void setAgency(Agency agency) {
        synchronized (OperationsAssociations.LOCK) {
            if (agency == this.agency) {
                return;
            }
            if (this.agency != null) {
                this.agency.forgetNotification(this);
            }
            if (agency != null && customer != null) {
                customer.forgetNotification(this);
                customer = null;
            }
            this.agency = agency;
            if (agency != null) {
                agency.attachNotification(this);
            }
        }
    }

    public Trip getTrip() {
        return trip;
    }

    public void setTrip(Trip trip) {
        synchronized (OperationsAssociations.LOCK) {
            if (trip == this.trip) {
                return;
            }
            if (this.trip != null) {
                this.trip.forgetNotification(this);
            }
            this.trip = trip;
            if (trip != null) {
                trip.attachNotification(this);
            }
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
        Notification other = (Notification) o;
        return notificationId.equals(other.notificationId);
    }

    @Override
    public int hashCode() {
        return notificationId.hashCode();
    }
}
