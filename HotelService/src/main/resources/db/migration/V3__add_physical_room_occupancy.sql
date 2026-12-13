ALTER TABLE hotel_bookings
    DROP CONSTRAINT chk_booking_status;

ALTER TABLE hotel_bookings
    ADD CONSTRAINT chk_booking_status
        CHECK (status IN ('PENDING', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED'));

CREATE TABLE hotel_rooms (
    id VARCHAR(36) NOT NULL,
    room_type_id VARCHAR(36) NOT NULL,
    room_number VARCHAR(30) NOT NULL,
    status VARCHAR(20) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_hotel_room_type FOREIGN KEY (room_type_id) REFERENCES hotel_room_types (id),
    CONSTRAINT uq_hotel_room_number UNIQUE (room_type_id, room_number),
    CONSTRAINT chk_hotel_room_status CHECK (status IN ('AVAILABLE', 'OCCUPIED'))
);

INSERT INTO hotel_rooms (id, room_type_id, room_number, status)
SELECT md5(room_type.id || ':' || room_number.number::text),
       room_type.id,
       'R' || lpad(room_number.number::text, 3, '0'),
       'AVAILABLE'
FROM hotel_room_types room_type
CROSS JOIN LATERAL generate_series(1, room_type.total_rooms) AS room_number(number);

CREATE TABLE hotel_booking_rooms (
    booking_id VARCHAR(36) NOT NULL,
    room_number VARCHAR(30) NOT NULL,
    CONSTRAINT fk_booking_room_booking FOREIGN KEY (booking_id)
        REFERENCES hotel_bookings (id) ON DELETE CASCADE,
    CONSTRAINT uq_booking_assigned_room UNIQUE (booking_id, room_number)
);

CREATE INDEX idx_hotel_rooms_type_status ON hotel_rooms (room_type_id, status);
CREATE INDEX idx_booking_rooms_number ON hotel_booking_rooms (room_number);
