CREATE INDEX idx_hotel_bookings_pending_expiry
    ON hotel_bookings (created_at)
    WHERE status = 'PENDING'
      AND payment_status IN ('UNPAID', 'CHECKOUT_PENDING', 'FAILED');
