CREATE TABLE hotel_room_types (
    id VARCHAR(36) NOT NULL,
    hotel_id VARCHAR(255) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(1000),
    max_guests INTEGER NOT NULL,
    total_rooms INTEGER NOT NULL,
    price_per_night NUMERIC(10, 2) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_room_type_hotel FOREIGN KEY (hotel_id) REFERENCES hotels (id)
);

CREATE INDEX idx_room_types_hotel ON hotel_room_types (hotel_id);

CREATE TABLE hotel_bookings (
    id VARCHAR(36) NOT NULL,
    room_type_id VARCHAR(36) NOT NULL,
    hotel_id VARCHAR(255) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL,
    guests INTEGER NOT NULL,
    rooms INTEGER NOT NULL,
    price_per_night NUMERIC(10, 2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_booking_room_type FOREIGN KEY (room_type_id) REFERENCES hotel_room_types (id),
    CONSTRAINT fk_booking_hotel FOREIGN KEY (hotel_id) REFERENCES hotels (id),
    CONSTRAINT chk_booking_dates CHECK (check_out > check_in),
    CONSTRAINT chk_booking_guests CHECK (guests > 0),
    CONSTRAINT chk_booking_rooms CHECK (rooms > 0),
    CONSTRAINT chk_booking_status CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED'))
);

CREATE INDEX idx_bookings_room_dates_status
    ON hotel_bookings (room_type_id, status, check_in, check_out);
CREATE INDEX idx_bookings_user_created ON hotel_bookings (user_id, created_at);
