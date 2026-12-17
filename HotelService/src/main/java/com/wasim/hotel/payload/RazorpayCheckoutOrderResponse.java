package com.wasim.hotel.payload;

public record RazorpayCheckoutOrderResponse(
        String keyId,
        String orderId,
        long amount,
        String currency,
        String name,
        String description,
        String prefillEmail) {
}
