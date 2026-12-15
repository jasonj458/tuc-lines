package gr.tuc.tuclines.model.users;

import gr.tuc.tuclines.model.operations.ChannelType;

public class Customer extends User {

    private String fullName;
    private String email;
    private String phone;
    private String billingDetails;
    private ChannelType notificationChannel;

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
}
