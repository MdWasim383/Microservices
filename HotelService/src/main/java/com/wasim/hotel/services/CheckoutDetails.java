package com.wasim.hotel.services;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CheckoutDetails(
        String bookingId,
        String bookingEmail,
        String hotelName,
        String roomTypeName,
        BigDecimal pricePerNight,
        int rooms,
        LocalDate checkIn,
        LocalDate checkOut,
        String attemptKey,
        String existingOrderId) {
}
