package com.wasim.user.services;

import com.wasim.user.entities.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface UserService {

    //create
    User saveUser(User user);

    //get all user
    List<User> getAllUser();

    Page<User> getUsers(Pageable pageable);

    boolean userExists(String userId);

    User getProfile(String userId);

    User saveProfile(String userId, String email, String name, String about);

    //get single user by id
    User getUser(String userId);

    User updateUser(String userId, User user);

    void deleteUser(String userId);

}
