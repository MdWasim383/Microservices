package com.wasim.rating.external;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "HOTEL-SERVICE")
public interface HotelReferenceClient {

    @GetMapping("/hotels/{hotelId}/exists")
    void checkHotelExists(@PathVariable("hotelId") String hotelId);
}
