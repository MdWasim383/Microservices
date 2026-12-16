ALTER TABLE hotel_bookings
    ADD COLUMN email_notification_status VARCHAR(20);

ALTER TABLE hotel_bookings
    ADD COLUMN email_notification_sent_at TIMESTAMP WITH TIME ZONE;
