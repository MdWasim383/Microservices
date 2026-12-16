package com.wasim.user.controllers;

import com.wasim.user.entities.User;
import com.wasim.user.services.UserService;
import com.wasim.user.exceptions.ResourceNotFoundException;
import com.wasim.user.payload.ApiResponse;
import com.wasim.user.payload.PagedResponse;
import com.wasim.user.payload.ProfileRequest;
import com.wasim.user.payload.PublicUserName;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
@Slf4j
@RestController
@RequestMapping("/users")
public class UserController {

    @Autowired
    private UserService userService;

    @GetMapping("/me")
    public ResponseEntity<User> getMyProfile(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(userService.getProfile(jwt.getSubject()));
    }

    @PutMapping("/me")
    public ResponseEntity<User> saveMyProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ProfileRequest request) {
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new IllegalStateException("Authenticated token does not contain an email claim");
        }
        return ResponseEntity.ok(userService.saveProfile(
                jwt.getSubject(), email, request.name(), request.about()));
    }

    @GetMapping("/{userId}/display-name")
    public ResponseEntity<PublicUserName> getPublicDisplayName(@PathVariable String userId) {
        User user = userService.getProfile(userId);
        return ResponseEntity.ok(new PublicUserName(user.getUserId(), user.getName()));
    }

    //create
    @PostMapping
    public ResponseEntity<User> createUser(@Valid @RequestBody User user) {
       User user1 = userService.saveUser(user);
       return ResponseEntity.status(HttpStatus.CREATED).body(user1);
    }

    // Get single user
    @GetMapping("/{userId}")
    @CircuitBreaker(name = "ratingHotelBreaker", fallbackMethod = "ratingHotelFallback")
    public ResponseEntity<?> getSingleUser(@PathVariable String userId){
        log.info("getSingleUser Handler : UserController");
        User user = userService.getUser(userId);
        return ResponseEntity.ok(user);
    }

    public ResponseEntity<?> ratingHotelFallback(String userId, Exception ex) {
        if (ex instanceof ResourceNotFoundException) {
            ApiResponse response = ApiResponse.builder()
                    .message(ex.getMessage())
                    .success(false)
                    .status(HttpStatus.NOT_FOUND)
                    .build();
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
        }
        log.error("Rating or hotel service unavailable for user {}: {}", userId, ex.getMessage());
        ApiResponse response = ApiResponse.builder()
                .message("User profile is temporarily unavailable because a dependent service is down")
                .success(false)
                .status(HttpStatus.SERVICE_UNAVAILABLE)
                .build();
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(response);
    }

    //Get all user
    @GetMapping
    public ResponseEntity<List<User>> getAllUser(){
        List<User> allUser = userService.getAllUser();
        return ResponseEntity.ok(allUser);
    }

    @GetMapping("/paged")
    public ResponseEntity<PagedResponse<User>> getUsers(
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        Page<User> users = userService.getUsers(pageable);
        return ResponseEntity.ok(PagedResponse.from(users));
    }

    @PutMapping("/{userId}")
    public ResponseEntity<User> updateUser(@PathVariable String userId, @Valid @RequestBody User user) {
        return ResponseEntity.ok(userService.updateUser(userId, user));
    }

    @GetMapping("/{userId}/exists")
    public ResponseEntity<Void> checkUserExists(@PathVariable String userId) {
        if (!userService.userExists(userId)) {
            throw new ResourceNotFoundException("User with given id is not available !! : " + userId);
        }
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> deleteUser(@PathVariable String userId) {
        userService.deleteUser(userId);
        return ResponseEntity.noContent().build();
    }
}
