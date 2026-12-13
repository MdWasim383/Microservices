package com.wasim.hotel.controllers;

import com.wasim.hotel.entites.Hotel;
import com.wasim.hotel.services.HotelService;
import com.wasim.hotel.exceptions.ResourceNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import com.wasim.hotel.payload.PagedResponse;

import java.util.List;

@RestController
@RequestMapping("/hotels")
public class HotelController {

    @Autowired
    private HotelService hotelService;

    //create

    @PostMapping
    public ResponseEntity<Hotel> createHotel(@Valid @RequestBody Hotel hotel){
        return ResponseEntity.status(HttpStatus.CREATED).body(hotelService.create(hotel));
    }
    //get single

    @GetMapping("/{hotelId}")
    public ResponseEntity<Hotel> getHotel(@PathVariable String hotelId) {
        return ResponseEntity.status(HttpStatus.OK).body(hotelService.get(hotelId));
    }

    @GetMapping("/{hotelId}/exists")
    public ResponseEntity<Void> checkHotelExists(@PathVariable String hotelId) {
        if (!hotelService.hotelExists(hotelId)) {
            throw new ResourceNotFoundException("hotel with given id not found !!");
        }
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{hotelId}")
    public ResponseEntity<Hotel> updateHotel(@PathVariable String hotelId, @Valid @RequestBody Hotel hotel) {
        return ResponseEntity.ok(hotelService.update(hotelId, hotel));
    }

    @DeleteMapping("/{hotelId}")
    public ResponseEntity<Void> deleteHotel(@PathVariable String hotelId) {
        hotelService.delete(hotelId);
        return ResponseEntity.noContent().build();
    }
    //get All

    @GetMapping
    public ResponseEntity<List<Hotel>> getAll(){
        return ResponseEntity.ok(hotelService.getAll());
    }

    @GetMapping("/paged")
    public ResponseEntity<PagedResponse<Hotel>> getHotels(
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        Page<Hotel> hotels = hotelService.getHotels(pageable);
        return ResponseEntity.ok(PagedResponse.from(hotels));
    }
}
