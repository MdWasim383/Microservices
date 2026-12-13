package com.wasim.rating.repositories;

import com.wasim.rating.entities.Rating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface RatingRepository extends JpaRepository<Rating,String> {

    //custom methods
    List<Rating> findByHotelId(String hotelId);
    List<Rating> findByUserId(String userId);
    Page<Rating> findByHotelId(String hotelId, Pageable pageable);
    Page<Rating> findByUserId(String userId, Pageable pageable);

}
