package com.wasim.hotel.payload;

import java.time.LocalDate;
import java.util.List;

public record OccupancyDashboardResponse(
        LocalDate date,
        long arrivalsToday,
        long departuresToday,
        long occupiedRooms,
        List<RoomOccupancyResponse> rooms) {
}
