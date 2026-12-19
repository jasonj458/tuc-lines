package gr.tuc.tuclines.model.operations;

import gr.tuc.tuclines.util.Require;

import java.time.LocalDateTime;

/** Ειδοποίηση προς πελάτη ή πρακτορείο (Σχ. 8.4). */
public class Notification {

    private final String notificationId;
    private final ChannelType channel;
    private String message;
    private LocalDateTime sentAt;
    private NotificationStatus status;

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
