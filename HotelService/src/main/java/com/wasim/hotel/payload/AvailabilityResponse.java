package com.wasim.hotel.payload;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AvailabilityResponse(
        String roomTypeId,
        String hotelId,
        String name,
        String description,
        int maxGuests,
        int totalRooms,
        int availableRooms,
        int reservedRooms,
        BigDecimal pricePerNight,
        LocalDate checkIn,
        LocalDate checkOut) {
}
