package com.wasim.hotel.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.FetchType;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "hotel_bookings")
public class HotelBooking {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(name = "room_type_id", nullable = false, length = 36)
    private String roomTypeId;

    @Column(name = "hotel_id", nullable = false, length = 255)
    private String hotelId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "guest_email", length = 255)
    private String guestEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_notification_status", length = 20)
    private EmailNotificationStatus emailNotificationStatus;

    @Column(name = "email_notification_sent_at")
    private Instant emailNotificationSentAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status", nullable = false, length = 20)
    private BookingPaymentStatus paymentStatus = BookingPaymentStatus.UNPAID;

    @Column(name = "razorpay_order_id", length = 255)
    @JsonIgnore
    private String razorpayOrderId;

    @Column(name = "razorpay_payment_id", length = 255)
    @JsonIgnore
    private String razorpayPaymentId;

    @Column(name = "razorpay_refund_id", length = 255)
    @JsonIgnore
    private String razorpayRefundId;

    @Column(name = "payment_attempt_key", length = 36)
    @JsonIgnore
    private String paymentAttemptKey;

    @Column(name = "check_in", nullable = false)
    private LocalDate checkIn;

    @Column(name = "check_out", nullable = false)
    private LocalDate checkOut;

    @Column(nullable = false)
    private int guests;

    @Column(nullable = false)
    private int rooms;

    @Column(name = "price_per_night", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerNight;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private BookingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "checked_in_at")
    private Instant checkedInAt;

    @Column(name = "checked_out_at")
    private Instant checkedOutAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "hotel_booking_rooms", joinColumns = @JoinColumn(name = "booking_id"))
    @Column(name = "room_number", nullable = false, length = 30)
    private List<String> assignedRoomNumbers = new ArrayList<>();

    protected HotelBooking() {
    }

    public HotelBooking(String id, String roomTypeId, String hotelId, String userId,
                        LocalDate checkIn, LocalDate checkOut, int guests, int rooms,
                        BigDecimal pricePerNight, BookingStatus status, Instant createdAt) {
        this.id = id;
        this.roomTypeId = roomTypeId;
        this.hotelId = hotelId;
        this.userId = userId;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.guests = guests;
        this.rooms = rooms;
        this.pricePerNight = pricePerNight;
        this.status = status;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getRoomTypeId() { return roomTypeId; }
    public String getHotelId() { return hotelId; }
    public String getUserId() { return userId; }
    public String getGuestEmail() { return guestEmail; }
    public EmailNotificationStatus getEmailNotificationStatus() { return emailNotificationStatus; }
    public Instant getEmailNotificationSentAt() { return emailNotificationSentAt; }
    public BookingPaymentStatus getPaymentStatus() { return paymentStatus; }
    public String getRazorpayOrderId() { return razorpayOrderId; }
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public String getRazorpayRefundId() { return razorpayRefundId; }
    public String getPaymentAttemptKey() { return paymentAttemptKey; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public int getGuests() { return guests; }
    public int getRooms() { return rooms; }
    public BigDecimal getPricePerNight() { return pricePerNight; }
    public BigDecimal getTotalAmount() {
        return pricePerNight.multiply(BigDecimal.valueOf(rooms))
                .multiply(BigDecimal.valueOf(ChronoUnit.DAYS.between(checkIn, checkOut)));
    }
    public BookingStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getCheckedInAt() { return checkedInAt; }
    public Instant getCheckedOutAt() { return checkedOutAt; }
    public List<String> getAssignedRoomNumbers() { return List.copyOf(assignedRoomNumbers); }
    public void setStatus(BookingStatus status) { this.status = status; }
    public void setGuestEmail(String guestEmail) { this.guestEmail = guestEmail; }
    public void setEmailNotificationStatus(EmailNotificationStatus emailNotificationStatus) {
        this.emailNotificationStatus = emailNotificationStatus;
    }
    public void setEmailNotificationSentAt(Instant emailNotificationSentAt) {
        this.emailNotificationSentAt = emailNotificationSentAt;
    }
    public void setPaymentStatus(BookingPaymentStatus paymentStatus) { this.paymentStatus = paymentStatus; }
    public void setRazorpayOrderId(String razorpayOrderId) { this.razorpayOrderId = razorpayOrderId; }
    public void setRazorpayPaymentId(String razorpayPaymentId) { this.razorpayPaymentId = razorpayPaymentId; }
    public void setRazorpayRefundId(String razorpayRefundId) { this.razorpayRefundId = razorpayRefundId; }
    public void setPaymentAttemptKey(String paymentAttemptKey) { this.paymentAttemptKey = paymentAttemptKey; }
    public void setCheckedInAt(Instant checkedInAt) { this.checkedInAt = checkedInAt; }
    public void setCheckedOutAt(Instant checkedOutAt) { this.checkedOutAt = checkedOutAt; }
    public void setAssignedRoomNumbers(List<String> assignedRoomNumbers) {
        this.assignedRoomNumbers = new ArrayList<>(assignedRoomNumbers);
    }
}
