package com.wasim.rating.services.impl;

import com.wasim.rating.entities.Rating;
import com.wasim.rating.exceptions.ResourceNotFoundException;
import com.wasim.rating.exceptions.ReferenceServiceUnavailableException;
import com.wasim.rating.exceptions.ReferencedResourceNotFoundException;
import com.wasim.rating.external.HotelReferenceClient;
import com.wasim.rating.external.UserReferenceClient;
import com.wasim.rating.repositories.RatingRepository;
import com.wasim.rating.services.RatingService;
import feign.FeignException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

@Service
public class RatingServiceImpl implements RatingService {

    @Autowired
    private RatingRepository repository;
    @Autowired
    private UserReferenceClient userReferenceClient;
    @Autowired
    private HotelReferenceClient hotelReferenceClient;

    @Override
    public Rating create(Rating rating) {
        validateUser(rating.getUserId());
        validateHotel(rating.getHotelId());
        String ratingId= UUID.randomUUID().toString();
        rating.setRatingId(ratingId);
        return repository.save(rating);
    }

    @Override
    public List<Rating> getRatings() {
        return repository.findAll();
    }

    @Override
    public Page<Rating> getRatings(Pageable pageable) {
        return repository.findAll(pageable);
    }

    @Override
    public List<Rating> getRatingByUserId(String userId) {
        return repository.findByUserId(userId);
    }

    @Override
    public List<Rating> getRatingByHotelId(String hotelId) {
        return repository.findByHotelId(hotelId);
    }

    @Override
    public Page<Rating> getRatingByUserId(String userId, Pageable pageable) {
        return repository.findByUserId(userId, pageable);
    }

    @Override
    public Page<Rating> getRatingByHotelId(String hotelId, Pageable pageable) {
        return repository.findByHotelId(hotelId, pageable);
    }

    @Override
    public Rating getRating(String ratingId) {
        return repository.findById(ratingId)
                .orElseThrow(() -> new ResourceNotFoundException("rating with given id not found"));
    }

    @Override
    public Rating update(String ratingId, Rating rating) {
        Rating existing = getRating(ratingId);
        validateUser(rating.getUserId());
        validateHotel(rating.getHotelId());
        existing.setUserId(rating.getUserId());
        existing.setHotelId(rating.getHotelId());
        existing.setRating(rating.getRating());
        existing.setFeedback(rating.getFeedback());
        return repository.save(existing);
    }

    @Override
    public void delete(String ratingId) {
        Rating existing = getRating(ratingId);
        repository.delete(existing);
    }

    private void validateUser(String userId) {
        validateReference("User", userId, () -> userReferenceClient.checkUserExists(userId));
    }

    private void validateHotel(String hotelId) {
        validateReference("Hotel", hotelId, () -> hotelReferenceClient.checkHotelExists(hotelId));
    }

    private void validateReference(String resourceName, String resourceId, Runnable lookup) {
        try {
            lookup.run();
        } catch (FeignException ex) {
            if (ex.status() == 404) {
                throw new ReferencedResourceNotFoundException(
                        resourceName + " with id " + resourceId + " does not exist");
            }
            throw new ReferenceServiceUnavailableException(
                    resourceName + " service could not verify id " + resourceId, ex);
        }
    }
}
