package com.wasim.hotel.services;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.wasim.hotel.entities.BookingStatus;
import com.wasim.hotel.payload.RazorpayCheckoutOrderResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;

@Service
public class RazorpayPaymentService {

    private final RestClient razorpayClient;
    private final RoomBookingService roomBookingService;
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;

    @Autowired
    public RazorpayPaymentService(
            RoomBookingService roomBookingService,
            ObjectMapper objectMapper,
            @Value("${hotel.payments.razorpay.enabled:false}") boolean enabled,
            @Value("${hotel.payments.razorpay.key-id:}") String keyId,
            @Value("${hotel.payments.razorpay.key-secret:}") String keySecret,
            @Value("${hotel.payments.razorpay.webhook-secret:}") String webhookSecret) {
        this(RestClient.builder().baseUrl("https://api.razorpay.com/v1").build(),
                roomBookingService, objectMapper, enabled, keyId, keySecret, webhookSecret);
    }

    RazorpayPaymentService(
            RestClient razorpayClient,
            RoomBookingService roomBookingService,
            ObjectMapper objectMapper,
            boolean enabled,
            String keyId,
            String keySecret,
            String webhookSecret) {
        this.razorpayClient = razorpayClient;
        this.roomBookingService = roomBookingService;
        this.objectMapper = objectMapper;
        this.enabled = enabled;
        this.keyId = keyId;
        this.keySecret = keySecret;
        this.webhookSecret = webhookSecret;
    }

    public RazorpayCheckoutOrderResponse createCheckout(String userId, String bookingId) {
        requireEnabled();
        requireCredentials();
        if (roomBookingService.expirePendingBookingIfOverdue(bookingId, userId, Instant.now())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This booking's payment window expired and the reservation was cancelled.");
        }
        CheckoutDetails checkout = roomBookingService.beginCheckout(userId, bookingId);
        long amount = amountInPaise(checkout.pricePerNight(), checkout.rooms(),
                java.time.temporal.ChronoUnit.DAYS.between(checkout.checkIn(), checkout.checkOut()));
        if (amount < 1) {
            roomBookingService.failCheckoutCreation(bookingId, checkout.attemptKey());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The booking total must be greater than zero");
        }

        String orderId = checkout.existingOrderId();
        if (orderId == null) {
            ObjectNode orderRequest = objectMapper.createObjectNode()
                    .put("amount", amount)
                    .put("currency", "INR")
                    .put("receipt", checkout.attemptKey());
            orderRequest.putObject("notes")
                    .put("booking_id", bookingId)
                    .put("payment_attempt", checkout.attemptKey());
            JsonNode order;
            try {
                order = razorpayClient.post()
                        .uri("/orders")
                        .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(orderRequest)
                        .retrieve()
                        .body(JsonNode.class);
            } catch (RuntimeException createException) {
                try {
                    JsonNode orders = razorpayClient.get()
                            .uri("/orders?receipt={receipt}", checkout.attemptKey())
                            .headers(headers -> headers.setBasicAuth(keyId, keySecret))
                            .retrieve()
                            .body(JsonNode.class);
                    order = findOrderByReceipt(orders, checkout.attemptKey());
                } catch (RuntimeException lookupException) {
                    createException.addSuppressed(lookupException);
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                            "Razorpay could not create or recover the checkout order.", createException);
                }
                if (order == null) {
                    roomBookingService.failCheckoutCreation(bookingId, checkout.attemptKey());
                    throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                            "Razorpay could not create an order. Retry the payment action.", createException);
                }
            }
            orderId = text(order, "id");
            if (orderId == null || order.path("amount").asLong(-1) != amount
                    || !"INR".equalsIgnoreCase(text(order, "currency"))) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                        "Razorpay returned an incomplete or mismatched order");
            }
            roomBookingService.saveRazorpayOrder(bookingId, checkout.attemptKey(), orderId);
        }

        return new RazorpayCheckoutOrderResponse(
                keyId, orderId, amount, "INR", checkout.hotelName(), checkout.roomTypeName(),
                checkout.bookingEmail());
    }

    public void cancelBooking(String bookingId, String userId, boolean administrator) {
        if (!enabled) {
            if (administrator) {
                roomBookingService.changeStatus(bookingId, BookingStatus.CANCELLED);
            } else {
                roomBookingService.cancelMyBooking(userId, bookingId);
            }
            return;
        }
        requireCredentials();
        CancellationDetails cancellation = roomBookingService.beginCancellation(bookingId, userId, administrator);
        if (cancellation.checkoutOrderId() != null) {
            roomBookingService.cancelPendingRazorpayCheckout(bookingId, cancellation.checkoutOrderId());
            return;
        }
        if (!cancellation.refundRequired() || cancellation.existingRefundId() != null) return;
        requestFullRefund(bookingId, cancellation.paymentId());
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void handleWebhook(String payload, String signatureHeader) {
        requireEnabled();
        verifySignature(payload, signatureHeader);
        JsonNode event;
        try {
            event = objectMapper.readTree(payload);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay webhook payload", exception);
        }

        JsonNode payment = event.path("payload").path("payment").path("entity");
        JsonNode refund = event.path("payload").path("refund").path("entity");
        switch (text(event, "event") == null ? "" : text(event, "event")) {
            case "payment.captured" -> {
                String bookingId = note(payment, "booking_id");
                String orderId = text(payment, "order_id");
                String paymentId = text(payment, "id");
                if (bookingId == null || orderId == null || paymentId == null
                        || payment.path("amount").isMissingNode()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Razorpay payment event is missing required payment details");
                }
                boolean refundLatePayment = roomBookingService.completeRazorpayPayment(
                        bookingId, orderId, paymentId, payment.path("amount").asLong(), text(payment, "currency"));
                if (refundLatePayment) requestFullRefund(bookingId, paymentId);
            }
            case "refund.processed", "refund.failed" -> {
                String bookingId = note(refund, "booking_id");
                String refundId = text(refund, "id");
                String status = text(refund, "status");
                if (bookingId != null && refundId != null && status != null) {
                    roomBookingService.updateRazorpayRefundStatus(
                            bookingId, refundId, "processed".equals(status));
                }
            }
            default -> {
                // Unhandled Razorpay events do not change booking state.
            }
        }
    }

    private void requestFullRefund(String bookingId, String paymentId) {
        if (paymentId == null || paymentId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The Razorpay payment cannot be refunded automatically");
        }
        ObjectNode refundRequest = objectMapper.createObjectNode();
        refundRequest.putObject("notes").put("booking_id", bookingId);
        JsonNode refund;
        try {
            refund = razorpayClient.post()
                    .uri("/payments/{paymentId}/refund", paymentId)
                    .headers(headers -> {
                        headers.setBasicAuth(keyId, keySecret);
                        headers.set("X-Refund-Idempotency", "booking-refund-" + bookingId);
                    })
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(refundRequest)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "Razorpay could not issue the refund. Retry cancellation.", exception);
        }
        String refundId = text(refund, "id");
        String status = text(refund, "status");
        if (refundId == null || status == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Razorpay returned an incomplete refund");
        }
        roomBookingService.completeRefundAndCancellation(
                bookingId, refundId, "processed".equals(status));
    }

    private void verifySignature(String payload, String signatureHeader) {
        if (webhookSecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Razorpay webhook secret is not configured");
        }
        if (signatureHeader == null || signatureHeader.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Razorpay signature is required");
        }
        byte[] expected = hmacSha256(webhookSecret, payload);
        byte[] actual;
        try {
            actual = HexFormat.of().parseHex(signatureHeader);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay signature", exception);
        }
        if (!MessageDigest.isEqual(expected, actual)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid Razorpay signature");
        }
    }

    private byte[] hmacSha256(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to validate Razorpay webhook signature", exception);
        }
    }

    private long amountInPaise(BigDecimal pricePerNight, int rooms, long nights) {
        return pricePerNight.multiply(BigDecimal.valueOf(rooms))
                .multiply(BigDecimal.valueOf(nights))
                .movePointRight(2)
                .longValueExact();
    }

    private JsonNode findOrderByReceipt(JsonNode orders, String receipt) {
        JsonNode items = orders == null ? null : orders.path("items");
        if (items == null || !items.isArray()) return null;
        for (JsonNode order : items) {
            if (receipt.equals(text(order, "receipt"))) return order;
        }
        return null;
    }

    private String note(JsonNode node, String field) {
        return text(node.path("notes"), field);
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value == null || value.isNull() || value.isMissingNode() ? null : value.asText();
    }

    private void requireEnabled() {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Razorpay payments are not enabled");
        }
    }

    private void requireCredentials() {
        if (keyId.isBlank() || keySecret.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Razorpay API credentials are not configured");
        }
    }
}
