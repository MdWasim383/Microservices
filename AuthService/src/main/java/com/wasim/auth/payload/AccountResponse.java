package com.wasim.auth.payload;

import java.util.List;

public record AccountResponse(String accountId, String email, List<String> roles) {
}
