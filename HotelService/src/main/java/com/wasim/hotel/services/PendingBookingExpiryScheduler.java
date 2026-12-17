package com.wasim.hotel.services;

import com.wasim.hotel.entities.BookingPaymentStatus;
import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.repositories.HotelBookingRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

@Component
@ConditionalOnProperty(name = "hotel.payments.razorpay.enabled", havingValue = "true")
public class PendingBookingExpiryScheduler {

    private static final int BATCH_SIZE = 100;
    private static final List<BookingPaymentStatus> UNPAID_STATUSES =
            List.of(BookingPaymentStatus.UNPAID, BookingPaymentStatus.CHECKOUT_PENDING,
                    BookingPaymentStatus.FAILED);

    private final HotelBookingRepository bookingRepository;
    private final RoomBookingService roomBookingService;
    private final long expirySeconds;

    public PendingBookingExpiryScheduler(
            HotelBookingRepository bookingRepository,
            RoomBookingService roomBookingService,
            @Value("${hotel.booking.pending-expiry-seconds:900}") long expirySeconds) {
        this.bookingRepository = bookingRepository;
        this.roomBookingService = roomBookingService;
        this.expirySeconds = expirySeconds;
    }

    @PostConstruct
    void validateConfiguration() {
        if (expirySeconds < 1) {
            throw new IllegalStateException("hotel.booking.pending-expiry-seconds must be at least one");
        }
    }

    @Scheduled(fixedDelayString = "${hotel.booking.pending-expiry-scan-interval-ms:60000}")
    public void expireOverdueBookings() {
        Instant now = Instant.now();
        Instant createdBefore = now.minusSeconds(expirySeconds);
        List<String> expiredBookingIds = bookingRepository.findPendingBookingIdsForExpiry(
                BookingStatus.PENDING, UNPAID_STATUSES, createdBefore, PageRequest.of(0, BATCH_SIZE));
        expiredBookingIds.forEach(bookingId -> roomBookingService.expirePendingBookingIfOverdue(bookingId, now));
    }
}
