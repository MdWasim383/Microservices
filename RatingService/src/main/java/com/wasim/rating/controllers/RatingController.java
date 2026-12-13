package com.wasim.rating.controllers;

import com.wasim.rating.entities.Rating;
import com.wasim.rating.services.RatingService;
import com.wasim.rating.payload.PagedResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

@RestController
@RequestMapping("/ratings")
public class RatingController {

    @Autowired
    private RatingService ratingService;

    //create rating
    @PostMapping
    public ResponseEntity<Rating> create(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Rating rating) {
        rating.setUserId(jwt.getSubject());
        return ResponseEntity.status(HttpStatus.CREATED).body(ratingService.create(rating));
    }

    //get all
    @GetMapping
    public ResponseEntity<List<Rating>> getRatings(){
        return ResponseEntity.ok(ratingService.getRatings());
    }

    @GetMapping("/paged")
    public ResponseEntity<PagedResponse<Rating>> getRatings(
            @PageableDefault(size = 20, sort = "ratingId", direction = Sort.Direction.ASC) Pageable pageable) {
        Page<Rating> ratings = ratingService.getRatings(pageable);
        return ResponseEntity.ok(PagedResponse.from(ratings));
    }

    @GetMapping("/{ratingId}")
    public ResponseEntity<Rating> getRating(@PathVariable String ratingId) {
        return ResponseEntity.ok(ratingService.getRating(ratingId));
    }

    @PutMapping("/{ratingId}")
    public ResponseEntity<Rating> update(@PathVariable String ratingId, @Valid @RequestBody Rating rating) {
        return ResponseEntity.ok(ratingService.update(ratingId, rating));
    }

    @DeleteMapping("/{ratingId}")
    public ResponseEntity<Void> delete(@PathVariable String ratingId) {
        ratingService.delete(ratingId);
        return ResponseEntity.noContent().build();
    }

    // get by u id
    @GetMapping("/users/{userId}")
    public ResponseEntity<List<Rating>> getRatingsByUserId(@PathVariable String userId){
        return ResponseEntity.ok(ratingService.getRatingByUserId(userId));
    }

    @GetMapping("/users/{userId}/paged")
    public ResponseEntity<PagedResponse<Rating>> getPagedRatingsByUserId(
            @PathVariable String userId,
            @PageableDefault(size = 20, sort = "ratingId", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(PagedResponse.from(ratingService.getRatingByUserId(userId, pageable)));
    }

    //get by h id
    @GetMapping("/hotels/{hotelId}")
    public ResponseEntity<List<Rating>> getRatingsByHotelId(@PathVariable String hotelId){
        return ResponseEntity.ok(ratingService.getRatingByHotelId(hotelId));
    }

    @GetMapping("/hotels/{hotelId}/paged")
    public ResponseEntity<PagedResponse<Rating>> getPagedRatingsByHotelId(
            @PathVariable String hotelId,
            @PageableDefault(size = 20, sort = "ratingId", direction = Sort.Direction.ASC) Pageable pageable) {
        return ResponseEntity.ok(PagedResponse.from(ratingService.getRatingByHotelId(hotelId, pageable)));
    }
}
