package com.wasim.rating.services;

import com.wasim.rating.entities.Rating;
import com.wasim.rating.exceptions.ResourceNotFoundException;
import com.wasim.rating.exceptions.ReferencedResourceNotFoundException;
import com.wasim.rating.external.HotelReferenceClient;
import com.wasim.rating.external.UserReferenceClient;
import com.wasim.rating.repositories.RatingRepository;
import com.wasim.rating.services.impl.RatingServiceImpl;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RatingServiceImplTest {

    @Mock
    private RatingRepository repository;

    @Mock
    private UserReferenceClient userReferenceClient;

    @Mock
    private HotelReferenceClient hotelReferenceClient;

    @InjectMocks
    private RatingServiceImpl ratingService;

    @Test
    void updateChangesExistingRating() {
        Rating existing = new Rating("rating-1", "user-1", "hotel-1", "3", "Old");
        Rating changes = new Rating(null, "user-2", "hotel-2", "5", "Excellent");
        when(repository.findById("rating-1")).thenReturn(Optional.of(existing));
        doNothing().when(userReferenceClient).checkUserExists("user-2");
        doNothing().when(hotelReferenceClient).checkHotelExists("hotel-2");
        when(repository.save(existing)).thenReturn(existing);

        Rating updated = ratingService.update("rating-1", changes);

        assertEquals("user-2", updated.getUserId());
        assertEquals("hotel-2", updated.getHotelId());
        assertEquals("5", updated.getRating());
        assertEquals("Excellent", updated.getFeedback());
        verify(repository).save(existing);
    }

    @Test
    void createChecksReferencesBeforeSaving() {
        Rating rating = new Rating(null, "user-1", "hotel-1", "5", "Great");
        doNothing().when(userReferenceClient).checkUserExists("user-1");
        doNothing().when(hotelReferenceClient).checkHotelExists("hotel-1");
        when(repository.save(rating)).thenReturn(rating);

        assertEquals(rating, ratingService.create(rating));

        verify(userReferenceClient).checkUserExists("user-1");
        verify(hotelReferenceClient).checkHotelExists("hotel-1");
        verify(repository).save(rating);
    }

    @Test
    void createRejectsRatingForMissingUser() {
        Rating rating = new Rating(null, "missing-user", "hotel-1", "5", "Great");
        doThrow(notFound()).when(userReferenceClient).checkUserExists("missing-user");

        assertThrows(ReferencedResourceNotFoundException.class, () -> ratingService.create(rating));

        verifyNoInteractions(hotelReferenceClient);
        verify(repository, never()).save(any());
    }

    @Test
    void deleteRemovesExistingRating() {
        Rating existing = new Rating("rating-1", "user-1", "hotel-1", "4", "Good");
        when(repository.findById("rating-1")).thenReturn(Optional.of(existing));

        ratingService.delete("rating-1");

        verify(repository).delete(existing);
    }

    @Test
    void getThrowsWhenRatingDoesNotExist() {
        when(repository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> ratingService.getRating("missing"));
    }

    @Test
    void getRatingsReturnsRequestedPage() {
        PageRequest request = PageRequest.of(0, 1);
        Rating rating = new Rating("rating-1", "user-1", "hotel-1", "5", "Great");
        when(repository.findAll(request)).thenReturn(new PageImpl<>(List.of(rating), request, 1));

        var result = ratingService.getRatings(request);

        assertEquals(1, result.getTotalElements());
        assertEquals(rating, result.getContent().get(0));
    }

    @Test
    void getRatingsByUserReturnsRequestedPage() {
        PageRequest request = PageRequest.of(1, 2);
        when(repository.findByUserId("user-1", request))
                .thenReturn(new PageImpl<>(List.of(), request, 3));

        var result = ratingService.getRatingByUserId("user-1", request);

        assertEquals(3, result.getTotalElements());
        assertEquals(1, result.getNumber());
        assertEquals(2, result.getTotalPages());
    }

    private FeignException notFound() {
        Request request = Request.create(
                Request.HttpMethod.GET,
                "http://user-service/users/missing",
                Map.of(),
                null,
                StandardCharsets.UTF_8,
                null);
        Response response = Response.builder()
                .status(404)
                .reason("Not Found")
                .request(request)
                .build();
        return FeignException.errorStatus("checkUserExists", response);
    }
}
