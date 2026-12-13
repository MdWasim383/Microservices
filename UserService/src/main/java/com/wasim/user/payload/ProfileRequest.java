package com.wasim.user.payload;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProfileRequest(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String about) {
}
