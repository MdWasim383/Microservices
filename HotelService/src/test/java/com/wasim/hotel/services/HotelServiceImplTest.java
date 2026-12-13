package com.wasim.hotel.services;

import com.wasim.hotel.entites.Hotel;
import com.wasim.hotel.exceptions.ResourceNotFoundException;
import com.wasim.hotel.repositories.HotelRepository;
import com.wasim.hotel.repositories.RoomTypeRepository;
import com.wasim.hotel.services.impl.HotelServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HotelServiceImplTest {

    @Mock
    private HotelRepository hotelRepository;

    @Mock
    private RoomTypeRepository roomTypeRepository;

    @InjectMocks
    private HotelServiceImpl hotelService;

    @Test
    void updateChangesExistingHotel() {
        Hotel existing = new Hotel("hotel-1", "Old", "Old location", "Old about");
        Hotel changes = new Hotel(null, "New", "New location", "New about");
        when(hotelRepository.findById("hotel-1")).thenReturn(Optional.of(existing));
        when(hotelRepository.save(existing)).thenReturn(existing);

        Hotel updated = hotelService.update("hotel-1", changes);

        assertEquals("New", updated.getName());
        assertEquals("New location", updated.getLocation());
        assertEquals("New about", updated.getAbout());
        verify(hotelRepository).save(existing);
    }

    @Test
    void deleteRemovesExistingHotel() {
        Hotel existing = new Hotel("hotel-1", "Hotel", "Location", "About");
        when(hotelRepository.findById("hotel-1")).thenReturn(Optional.of(existing));
        when(roomTypeRepository.existsByHotelId("hotel-1")).thenReturn(false);

        hotelService.delete("hotel-1");

        verify(hotelRepository).delete(existing);
    }

    @Test
    void getThrowsWhenHotelDoesNotExist() {
        when(hotelRepository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> hotelService.get("missing"));
    }

    @Test
    void getHotelsReturnsRequestedPage() {
        PageRequest request = PageRequest.of(0, 1);
        Hotel hotel = new Hotel("hotel-1", "Hotel", "Location", "About");
        when(hotelRepository.findAll(request)).thenReturn(new PageImpl<>(List.of(hotel), request, 1));

        var result = hotelService.getHotels(request);

        assertEquals(1, result.getTotalElements());
        assertEquals(hotel, result.getContent().get(0));
    }
}
