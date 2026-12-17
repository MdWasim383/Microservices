package com.wasim.hotel.services;

public record CancellationDetails(
        String bookingId,
        String paymentId,
        boolean refundRequired,
        String existingRefundId,
        String checkoutOrderId) {
}
