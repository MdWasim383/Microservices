package com.wasim.hotel.events;

import com.wasim.hotel.entities.BookingStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BookingStatusChangedEvent(
        String bookingId,
        String guestEmail,
        String hotelId,
        String roomTypeId,
        LocalDate checkIn,
        LocalDate checkOut,
        int guests,
        int rooms,
        BigDecimal pricePerNight,
        List<String> assignedRoomNumbers,
        BookingStatus status) {

    public BookingStatusChangedEvent {
        assignedRoomNumbers = List.copyOf(assignedRoomNumbers);
    }
}
