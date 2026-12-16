package com.wasim.hotel.payload;

import com.wasim.hotel.entities.RoomUnitStatus;
import jakarta.validation.constraints.NotNull;

public record RoomUnitStatusRequest(@NotNull RoomUnitStatus status) {
}
