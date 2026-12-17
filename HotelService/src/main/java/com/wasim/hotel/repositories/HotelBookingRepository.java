package com.wasim.hotel.repositories;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.BookingPaymentStatus;
import com.wasim.hotel.entities.HotelBooking;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;

import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

public interface HotelBookingRepository extends JpaRepository<HotelBooking, String> {

    boolean existsByRoomTypeId(String roomTypeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select booking from HotelBooking booking where booking.id = :id")
    java.util.Optional<HotelBooking> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select coalesce(sum(booking.rooms), 0)
            from HotelBooking booking
            where booking.roomTypeId = :roomTypeId
              and booking.status in :statuses
              and booking.checkIn < :checkOut
              and booking.checkOut > :checkIn
            """)
    long countReservedRooms(@Param("roomTypeId") String roomTypeId,
                            @Param("checkIn") LocalDate checkIn,
                            @Param("checkOut") LocalDate checkOut,
                            @Param("statuses") List<BookingStatus> statuses);

    List<HotelBooking> findByUserIdOrderByCreatedAtDesc(String userId);

    List<HotelBooking> findByRoomTypeIdAndStatusIn(String roomTypeId, List<BookingStatus> statuses);

    @Query("""
            select booking.id from HotelBooking booking
            where booking.status = :status
              and booking.paymentStatus in :paymentStatuses
              and booking.createdAt <= :createdBefore
            order by booking.createdAt asc
            """)
    List<String> findPendingBookingIdsForExpiry(
            @Param("status") BookingStatus status,
            @Param("paymentStatuses") List<BookingPaymentStatus> paymentStatuses,
            @Param("createdBefore") Instant createdBefore,
            Pageable pageable);

    @Query("""
            select booking from HotelBooking booking
            where booking.roomTypeId = :roomTypeId
              and booking.status in :statuses
              and booking.checkIn < :checkOut
              and booking.checkOut > :checkIn
            """)
    List<HotelBooking> findOverlappingBookings(
            @Param("roomTypeId") String roomTypeId,
            @Param("statuses") List<BookingStatus> statuses,
            @Param("checkOut") LocalDate checkOut,
            @Param("checkIn") LocalDate checkIn);

    @Query("select count(booking) from HotelBooking booking where booking.checkIn = :date and booking.status in :statuses")
    long countByArrivalDateAndStatusIn(
            @Param("date") LocalDate date, @Param("statuses") List<BookingStatus> statuses);

    @Query("select count(booking) from HotelBooking booking where booking.checkOut = :date and booking.status in :statuses")
    long countByDepartureDateAndStatusIn(
            @Param("date") LocalDate date, @Param("statuses") List<BookingStatus> statuses);

    List<HotelBooking> findAllByOrderByCreatedAtDesc();
}
