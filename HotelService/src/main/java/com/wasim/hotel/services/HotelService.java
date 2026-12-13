package com.wasim.hotel.services;

import com.wasim.hotel.entites.Hotel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface HotelService {

    //create
    Hotel create(Hotel hotel);

    //getAll
    List<Hotel> getAll();

    Page<Hotel> getHotels(Pageable pageable);

    boolean hotelExists(String id);

    //getSingle
    Hotel get(String id);

    Hotel update(String id, Hotel hotel);

    void delete(String id);

}
