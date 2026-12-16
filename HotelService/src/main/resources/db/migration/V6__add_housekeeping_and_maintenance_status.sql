ALTER TABLE hotel_rooms
    DROP CONSTRAINT chk_hotel_room_status;

ALTER TABLE hotel_rooms
    ADD CONSTRAINT chk_hotel_room_status
        CHECK (status IN ('AVAILABLE', 'OCCUPIED', 'CLEANING', 'MAINTENANCE'));
