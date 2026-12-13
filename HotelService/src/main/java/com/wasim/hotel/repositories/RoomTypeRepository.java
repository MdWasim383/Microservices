package com.wasim.hotel.repositories;

import com.wasim.hotel.entities.RoomType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoomTypeRepository extends JpaRepository<RoomType, String> {

    boolean existsByHotelId(String hotelId);

    List<RoomType> findByHotelIdOrderByPricePerNightAsc(String hotelId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select roomType from RoomType roomType where roomType.id = :id")
    Optional<RoomType> findByIdForUpdate(@Param("id") String id);
}
