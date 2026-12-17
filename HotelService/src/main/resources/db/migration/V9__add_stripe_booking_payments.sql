ALTER TABLE hotel_bookings
    ADD COLUMN payment_status VARCHAR(20) NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN stripe_checkout_session_id VARCHAR(255),
    ADD COLUMN stripe_checkout_url VARCHAR(2048),
    ADD COLUMN stripe_payment_intent_id VARCHAR(255),
    ADD COLUMN stripe_refund_id VARCHAR(255),
    ADD COLUMN payment_attempt_key VARCHAR(36);

ALTER TABLE hotel_bookings
    ADD CONSTRAINT chk_booking_payment_status
        CHECK (payment_status IN ('UNPAID', 'CHECKOUT_PENDING', 'PAID', 'REFUND_PENDING', 'REFUNDED', 'REFUND_FAILED', 'FAILED'));

CREATE UNIQUE INDEX idx_booking_stripe_checkout_session
    ON hotel_bookings (stripe_checkout_session_id)
    WHERE stripe_checkout_session_id IS NOT NULL;
