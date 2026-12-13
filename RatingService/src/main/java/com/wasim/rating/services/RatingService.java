package com.wasim.rating.services;

import com.wasim.rating.entities.Rating;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface RatingService {

    //create

    Rating create(Rating rating);

    //get all ratings

    List<Rating> getRatings();

    Page<Rating> getRatings(Pageable pageable);

    //get by userId

    List<Rating> getRatingByUserId(String userId);

    //get by hotelId

    List<Rating> getRatingByHotelId(String hotelId);

    Page<Rating> getRatingByUserId(String userId, Pageable pageable);

    Page<Rating> getRatingByHotelId(String hotelId, Pageable pageable);

    Rating getRating(String ratingId);

    Rating update(String ratingId, Rating rating);

    void delete(String ratingId);
}
