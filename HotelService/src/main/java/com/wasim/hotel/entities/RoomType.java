package com.wasim.hotel.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Entity
@Table(name = "hotel_room_types")
public class RoomType {

    @Id
    @Column(length = 36, nullable = false)
    private String id;

    @Column(name = "hotel_id", nullable = false, length = 255)
    private String hotelId;

    @NotBlank
    @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String name;

    @Size(max = 1000)
    @Column(length = 1000)
    private String description;

    @Min(1)
    @Column(name = "max_guests", nullable = false)
    private int maxGuests;

    @Min(1)
    @Column(name = "total_rooms", nullable = false)
    private int totalRooms;

    @DecimalMin("0.00")
    @Column(name = "price_per_night", nullable = false, precision = 10, scale = 2)
    private BigDecimal pricePerNight;

    protected RoomType() {
    }

    public RoomType(String id, String hotelId, String name, String description, int maxGuests,
                    int totalRooms, BigDecimal pricePerNight) {
        this.id = id;
        this.hotelId = hotelId;
        this.name = name;
        this.description = description;
        this.maxGuests = maxGuests;
        this.totalRooms = totalRooms;
        this.pricePerNight = pricePerNight;
    }

    public String getId() { return id; }
    public String getHotelId() { return hotelId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public int getMaxGuests() { return maxGuests; }
    public int getTotalRooms() { return totalRooms; }
    public BigDecimal getPricePerNight() { return pricePerNight; }

    public void updateFrom(RoomType roomType) {
        this.name = roomType.name;
        this.description = roomType.description;
        this.maxGuests = roomType.maxGuests;
        this.totalRooms = roomType.totalRooms;
        this.pricePerNight = roomType.pricePerNight;
    }
}
