package com.wasim.rating.entities;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "user_ratings")
public class Rating {

    @Id
    private String ratingId;
    @NotBlank
    private String userId;
    @NotBlank
    private String hotelId;
    @NotBlank
    @Pattern(regexp = "[1-5]", message = "must be an integer from 1 to 5")
    private String rating;
    @Size(max = 2000)
    @Column(length = 2000)
    private String feedback;
}
