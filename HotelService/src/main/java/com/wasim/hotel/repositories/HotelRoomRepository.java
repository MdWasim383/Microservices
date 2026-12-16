package com.wasim.hotel.repositories;

import com.wasim.hotel.entities.HotelRoom;
import com.wasim.hotel.entities.RoomUnitStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HotelRoomRepository extends JpaRepository<HotelRoom, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select room from HotelRoom room where room.id = :id")
    Optional<HotelRoom> findByIdForUpdate(@Param("id") String id);

    List<HotelRoom> findByRoomTypeIdOrderByRoomNumberAsc(String roomTypeId);

    List<HotelRoom> findByRoomTypeIdAndStatusOrderByRoomNumberDesc(
            String roomTypeId, RoomUnitStatus status);

    List<HotelRoom> findByStatusOrderByRoomTypeIdAscRoomNumberAsc(RoomUnitStatus status);
}
