package com.lcwd.rating.services;

import com.lcwd.rating.entities.Rating;

import java.util.List;

public interface RatingService {

    //create

    Rating create(Rating rating);

    //get all ratings

    List<Rating> getRatings();

    //get by userId

    List<Rating> getRatingByUserId(String userId);

    //get by hotelId

    List<Rating> getRatingByHotelId(String hotelId);
}
