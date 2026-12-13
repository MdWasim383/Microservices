package com.wasim.hotel.payload;

import com.wasim.hotel.entities.BookingStatus;
import jakarta.validation.constraints.NotNull;

public record BookingStatusRequest(@NotNull BookingStatus status) {
}
