package com.wasim.hotel.repositories;

import com.wasim.hotel.entities.HotelRoom;
import com.wasim.hotel.entities.RoomUnitStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotelRoomRepository extends JpaRepository<HotelRoom, String> {

    List<HotelRoom> findByRoomTypeIdOrderByRoomNumberAsc(String roomTypeId);

    List<HotelRoom> findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
            String roomTypeId, RoomUnitStatus status);

    List<HotelRoom> findByStatusOrderByRoomTypeIdAscRoomNumberAsc(RoomUnitStatus status);
}
