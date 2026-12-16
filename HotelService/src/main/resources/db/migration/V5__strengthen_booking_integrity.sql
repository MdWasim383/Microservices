ALTER TABLE hotel_room_types
    ADD CONSTRAINT chk_room_type_inventory CHECK (total_rooms >= 0),
    ADD CONSTRAINT chk_room_type_capacity CHECK (max_guests > 0),
    ADD CONSTRAINT chk_room_type_price CHECK (price_per_night >= 0);

CREATE INDEX idx_bookings_hotel_status_dates
    ON hotel_bookings (hotel_id, status, check_in, check_out);

CREATE INDEX idx_bookings_room_overlap
    ON hotel_bookings (room_type_id, check_in, check_out)
    WHERE status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN');

