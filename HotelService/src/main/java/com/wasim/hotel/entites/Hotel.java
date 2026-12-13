package com.wasim.hotel.entites;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "hotels")
public class Hotel {

    @Id
    private String id;
    @NotBlank
    @Size(max = 150)
    @Column(length = 150)
    private String name;
    @NotBlank
    @Size(max = 255)
    private String location;
    @Size(max = 2000)
    @Column(length = 2000)
    private String about;
}
