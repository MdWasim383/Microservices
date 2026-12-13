package com.wasim.hotel.services.impl;

import com.wasim.hotel.entites.Hotel;
import com.wasim.hotel.exceptions.ResourceNotFoundException;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import com.wasim.hotel.exceptions.BookingConflictException;
import com.wasim.hotel.services.HotelService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

@Service
public class HotelServiceImpl implements HotelService {

    @Autowired
    private HotelRepository hotelRepository;
    @Autowired
    private RoomTypeRepository roomTypeRepository;

    @Override
    public Hotel create(Hotel hotel) {
       String hotelId= UUID.randomUUID().toString();
        hotel.setId(hotelId);
        return hotelRepository.save(hotel);
    }

    @Override
    public List<Hotel> getAll() {
        return hotelRepository.findAll();
    }

    @Override
    public Page<Hotel> getHotels(Pageable pageable) {
        return hotelRepository.findAll(pageable);
    }

    @Override
    public boolean hotelExists(String id) {
        return hotelRepository.existsById(id);
    }

    @Override
    public Hotel get(String id) {
        return hotelRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("hotel with given id not found !!"));
    }

    @Override
    public Hotel update(String id, Hotel hotel) {
        Hotel existing = get(id);
        existing.setName(hotel.getName());
        existing.setLocation(hotel.getLocation());
        existing.setAbout(hotel.getAbout());
        return hotelRepository.save(existing);
    }

    @Override
    public void delete(String id) {
        Hotel existing = get(id);
        if (roomTypeRepository.existsByHotelId(id)) {
            throw new BookingConflictException("Remove this hotel's room types before deleting the hotel");
        }
        hotelRepository.delete(existing);
    }
}
