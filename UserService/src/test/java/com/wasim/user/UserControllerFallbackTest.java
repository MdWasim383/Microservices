package com.wasim.user;

import com.wasim.user.controllers.UserController;
import com.wasim.user.exceptions.ResourceNotFoundException;
import com.wasim.user.payload.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserControllerFallbackTest {

    private final UserController controller = new UserController();

    @Test
    void fallbackReturns404ForMissingUser() {
        ResourceNotFoundException exception =
                new ResourceNotFoundException("User with given id is not available");

        ResponseEntity<?> response = controller.ratingHotelFallback("missing", exception);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        ApiResponse body = (ApiResponse) response.getBody();
        assertEquals(false, body.isSuccess());
    }

    @Test
    void fallbackReturns503ForDependencyFailure() {
        ResponseEntity<?> response =
                controller.ratingHotelFallback("user-1", new RuntimeException("connection refused"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        ApiResponse body = (ApiResponse) response.getBody();
        assertEquals(false, body.isSuccess());
    }
}
