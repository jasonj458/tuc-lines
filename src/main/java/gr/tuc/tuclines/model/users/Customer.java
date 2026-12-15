package gr.tuc.tuclines.model.users;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import gr.tuc.tuclines.model.booking.Booking;
import gr.tuc.tuclines.model.operations.ChannelType;

public class Customer extends User {

    private String fullName;
    private String email;
    private String phone;
    private String billingDetails;
    private ChannelType notificationChannel;
    private final List<PaymentMethod> paymentMethods = new ArrayList<>();
    private final List<Booking> bookings = new ArrayList<>();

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

    public List<PaymentMethod> getPaymentMethods() {
        synchronized (UserAssociations.LOCK) {
            return List.copyOf(paymentMethods);
        }
    }

    public void addPaymentMethod(PaymentMethod paymentMethod) {
        Objects.requireNonNull(paymentMethod, "paymentMethod");
        synchronized (UserAssociations.LOCK) {
            Customer owner = paymentMethod.getOwner();
            if (owner != null && owner != this) {
                throw new IllegalArgumentException("payment method belongs to a different customer");
            }
            if (paymentMethods.contains(paymentMethod)) {
                return;
            }
            paymentMethod.setOwner(this);
            paymentMethods.add(paymentMethod);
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
            if (!bookings.contains(booking)) {
                bookings.add(booking);
            }
        }
    }

    public void removeBooking(Booking booking) {
        if (booking == null) {
            return;
        }
        synchronized (UserAssociations.LOCK) {
            bookings.remove(booking);
        }
    }
}
