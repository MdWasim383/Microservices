package com.wasim.rating.external;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "USER-SERVICE")
public interface UserReferenceClient {

    @GetMapping("/users/{userId}/exists")
    void checkUserExists(@PathVariable("userId") String userId);
}
