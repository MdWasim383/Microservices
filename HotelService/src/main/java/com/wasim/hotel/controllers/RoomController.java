package com.wasim.hotel.controllers;

import com.wasim.hotel.entities.HotelRoom;
import com.wasim.hotel.entities.RoomUnitStatus;
import com.wasim.hotel.entities.RoomType;
import com.wasim.hotel.payload.AvailabilityResponse;
import com.wasim.hotel.payload.RoomUnitStatusRequest;
import com.wasim.hotel.payload.RoomTypeRequest;
import com.wasim.hotel.services.RoomBookingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/hotels")
public class RoomController {

    private final RoomBookingService roomBookingService;

    public RoomController(RoomBookingService roomBookingService) {
        this.roomBookingService = roomBookingService;
    }

    @PostMapping("/{hotelId}/rooms")
    public ResponseEntity<RoomType> addRoomType(
            @PathVariable String hotelId, @Valid @RequestBody RoomTypeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(roomBookingService.addRoomType(hotelId, request));
    }

    @GetMapping("/{hotelId}/rooms")
    public List<RoomType> getRoomTypes(@PathVariable String hotelId) {
        return roomBookingService.getRoomTypes(hotelId);
    }

    @GetMapping("/{hotelId}/rooms/availability")
    public List<AvailabilityResponse> findAvailability(
            @PathVariable String hotelId,
            @RequestParam LocalDate checkIn,
            @RequestParam LocalDate checkOut,
            @RequestParam int guests) {
        return roomBookingService.findAvailability(hotelId, checkIn, checkOut, guests);
    }

    @PutMapping("/rooms/{roomTypeId}")
    public RoomType updateRoomType(
            @PathVariable String roomTypeId, @Valid @RequestBody RoomTypeRequest request) {
        return roomBookingService.updateRoomType(roomTypeId, request);
    }

    @DeleteMapping("/rooms/{roomTypeId}")
    public ResponseEntity<Void> deleteRoomType(@PathVariable String roomTypeId) {
        roomBookingService.deleteRoomType(roomTypeId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/physical-rooms/{roomId}/status")
    public HotelRoom changeRoomStatus(
            @PathVariable String roomId, @Valid @RequestBody RoomUnitStatusRequest request) {
        return roomBookingService.changeRoomUnitStatus(roomId, request.status());
    }
}
