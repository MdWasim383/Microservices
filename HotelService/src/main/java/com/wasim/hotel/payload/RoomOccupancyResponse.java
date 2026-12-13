package com.wasim.hotel.payload;

import com.wasim.hotel.entities.RoomUnitStatus;

public record RoomOccupancyResponse(
        String roomId,
        String hotelId,
        String roomTypeId,
        String roomTypeName,
        String roomNumber,
        RoomUnitStatus status) {
}
