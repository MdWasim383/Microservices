package com.wasim.hotel.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "hotel_rooms")
public class HotelRoom {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(name = "room_type_id", nullable = false, length = 36)
    private String roomTypeId;

    @Column(name = "room_number", nullable = false, length = 30)
    private String roomNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RoomUnitStatus status;

    protected HotelRoom() {
    }

    public HotelRoom(String id, String roomTypeId, String roomNumber, RoomUnitStatus status) {
        this.id = id;
        this.roomTypeId = roomTypeId;
        this.roomNumber = roomNumber;
        this.status = status;
    }

    public String getId() { return id; }
    public String getRoomTypeId() { return roomTypeId; }
    public String getRoomNumber() { return roomNumber; }
    public RoomUnitStatus getStatus() { return status; }
    public void setStatus(RoomUnitStatus status) { this.status = status; }
}
