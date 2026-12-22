package gr.tuc.tuclines.model.users;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.operations.ChannelType;
import gr.tuc.tuclines.model.operations.Notification;
import gr.tuc.tuclines.model.operations.OperationsAssociations;

public class Customer extends User {

    private String fullName;
    private String email;
    private String phone;
    private String billingDetails;
    private ChannelType notificationChannel;
    private LocalDate dateOfBirth;              // [0..1]: λείπει από τους πελάτες του παλιού συστήματος
    private final List<PaymentMethod> paymentMethods = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();
    private final List<Notification> notifications = new ArrayList<>();

    public Customer(String username, String password, String fullName, String email, String phone,
            String billingDetails, ChannelType notificationChannel) {
        super(username, password);
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.billingDetails = billingDetails;
        this.notificationChannel = notificationChannel;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getBillingDetails() {
        return billingDetails;
    }

    public void setBillingDetails(String billingDetails) {
        this.billingDetails = billingDetails;
    }

    public ChannelType getNotificationChannel() {
        return notificationChannel;
    }

    public void setNotificationChannel(ChannelType notificationChannel) {
        this.notificationChannel = notificationChannel;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public List<PaymentMethod> getPaymentMethods() {
        synchronized (UserAssociations.LOCK) {
            return List.copyOf(paymentMethods);
        }
    }

    public void addPaymentMethod(PaymentMethod paymentMethod) {
        Objects.requireNonNull(paymentMethod, "paymentMethod");
        PaymentMethodType type = Objects.requireNonNull(paymentMethod.getMethodType(), "methodType");
        synchronized (UserAssociations.LOCK) {
            Customer owner = paymentMethod.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalArgumentException("payment method belongs to a different customer");
            }
            for (PaymentMethod existing : paymentMethods) {
                if (existing == paymentMethod) {
                    return;
                }
                if (existing.getMethodType() == type) {
                    throw new IllegalArgumentException("payment method already defined for " + type);
                }
            }
            paymentMethod.setOwner(this);
            paymentMethods.add(paymentMethod);
        }
    }

    /** Removes the exact instance without clearing its owner, for atomic transfers. */
    void detachPaymentMethod(PaymentMethod paymentMethod) {
        synchronized (UserAssociations.LOCK) {
            for (int i = 0; i < paymentMethods.size(); i++) {
                if (paymentMethods.get(i) == paymentMethod) {
                    paymentMethods.remove(i);
                    return;
                }
            }
        }
    }

    public void removePaymentMethod(PaymentMethod paymentMethod) {
        if (paymentMethod == null) {
            return;
        }
        synchronized (UserAssociations.LOCK) {
            if (paymentMethod.getOwner() != this || !paymentMethods.contains(paymentMethod)) {
                return;
            }
            paymentMethods.remove(paymentMethod);
            paymentMethod.setOwner(null);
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
            booking.assignCustomer(this);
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
                    booking.assignCustomer(null);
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
            notification.setCustomer(this);
        }
    }

    public void detachNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            if (notification.getCustomer() == this) {
                notification.setCustomer(null);
            } else {
                notifications.remove(notification);
            }
        }
    }

    /** Called by {@link Notification#setCustomer(Customer)} to keep the back-reference in sync. */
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

    /** Called by {@link Notification#setCustomer(Customer)} when the link moves elsewhere. */
    public void forgetNotification(Notification notification) {
        if (notification == null) {
            return;
        }
        synchronized (OperationsAssociations.LOCK) {
            notifications.remove(notification);
        }
    }
}
