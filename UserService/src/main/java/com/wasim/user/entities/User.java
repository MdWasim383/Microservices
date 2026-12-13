package com.wasim.user.entities;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Entity
@Table(name = "micro_users")
public class User {

    @Id
    @Column(name = "ID")
    private String userId;

    @Column(name = "NAME")
    @NotBlank
    @Size(max = 100)
    private String name;

    @Column(name= "EMAIL")
    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @Column(name = "ABOUT", length = 1000)
    @Size(max = 1000)
    private String about;

    @Transient
    private List<Rating> ratings= new ArrayList<>();

}
