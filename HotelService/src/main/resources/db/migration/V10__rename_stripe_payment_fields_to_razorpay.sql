ALTER TABLE hotel_bookings
    RENAME COLUMN stripe_checkout_session_id TO razorpay_order_id;

ALTER TABLE hotel_bookings
    DROP COLUMN stripe_checkout_url;

ALTER TABLE hotel_bookings
    RENAME COLUMN stripe_payment_intent_id TO razorpay_payment_id;

ALTER TABLE hotel_bookings
    RENAME COLUMN stripe_refund_id TO razorpay_refund_id;

ALTER INDEX idx_booking_stripe_checkout_session
    RENAME TO idx_booking_razorpay_order;
