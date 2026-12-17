package com.wasim.hotel.controllers;

import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.entities.HotelBooking;
import com.wasim.hotel.payload.BookingRequest;
import com.wasim.hotel.payload.BookingStatusRequest;
import com.wasim.hotel.payload.OccupancyDashboardResponse;
import com.wasim.hotel.payload.RazorpayCheckoutOrderResponse;
import com.wasim.hotel.services.RoomBookingService;
import com.wasim.hotel.services.RazorpayPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/hotels/bookings")
public class BookingController {

    private final RoomBookingService roomBookingService;
    private final RazorpayPaymentService razorpayPaymentService;

    public BookingController(RoomBookingService roomBookingService, RazorpayPaymentService razorpayPaymentService) {
        this.roomBookingService = roomBookingService;
        this.razorpayPaymentService = razorpayPaymentService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HotelBooking create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody BookingRequest request) {
        return roomBookingService.createBooking(jwt.getSubject(), jwt.getClaimAsString("email"), request);
    }

    @GetMapping("/mine")
    public List<HotelBooking> mine(@AuthenticationPrincipal Jwt jwt) {
        return roomBookingService.getMyBookings(jwt.getSubject());
    }

    @GetMapping
    public List<HotelBooking> all() {
        return roomBookingService.getAllBookings();
    }

    @GetMapping("/occupancy")
    public OccupancyDashboardResponse occupancy() {
        return roomBookingService.getOccupancyDashboard();
    }

    @PutMapping("/{bookingId}/status")
    public HotelBooking changeStatus(
            @PathVariable String bookingId, @Valid @RequestBody BookingStatusRequest request) {
        if (request.status() == BookingStatus.CANCELLED) {
            razorpayPaymentService.cancelBooking(bookingId, null, true);
            return roomBookingService.getBooking(bookingId);
        }
        return roomBookingService.changeStatus(bookingId, request.status());
    }

    @PostMapping("/{bookingId}/checkout")
    public RazorpayCheckoutOrderResponse checkout(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String bookingId) {
        return razorpayPaymentService.createCheckout(jwt.getSubject(), bookingId);
    }

    @PostMapping("/{bookingId}/assign-rooms")
    public HotelBooking assignRooms(@PathVariable String bookingId) {
        return roomBookingService.assignRooms(bookingId);
    }

    @PostMapping("/{bookingId}/check-in")
    public HotelBooking checkIn(@PathVariable String bookingId) {
        return roomBookingService.checkIn(bookingId);
    }

    @PostMapping("/{bookingId}/check-out")
    public HotelBooking checkOut(@PathVariable String bookingId) {
        return roomBookingService.checkOut(bookingId);
    }

    @DeleteMapping("/{bookingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String bookingId) {
        razorpayPaymentService.cancelBooking(bookingId, jwt.getSubject(), false);
    }
}
