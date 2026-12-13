package com.wasim.user.services.impl;

import com.wasim.user.entities.Hotel;
import com.wasim.user.entities.Rating;
import com.wasim.user.entities.User;
import com.wasim.user.exceptions.ResourceNotFoundException;
import com.wasim.user.external.services.HotelService;
import com.wasim.user.repositories.UserRepository;
import com.wasim.user.services.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private HotelService hotelService;

    @Autowired
    private RestTemplate restTemplate;
    private Logger logger = LoggerFactory.getLogger(UserServiceImpl.class);

    @Override
    public User saveUser(User user) {
        // generate unique id
      String randomUserId=  UUID.randomUUID().toString();
      user.setUserId(randomUserId);
        return userRepository.save(user);
    }

    @Override
    public List<User> getAllUser() {
        return userRepository.findAll();
    }

    @Override
    public Page<User> getUsers(Pageable pageable) {
        return userRepository.findAll(pageable);
    }

    @Override
    public boolean userExists(String userId) {
        return userRepository.existsById(userId);
    }

    @Override
    public User getProfile(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile is not available for account " + userId));
    }

    @Override
    public User saveProfile(String userId, String email, String name, String about) {
        User profile = userRepository.findById(userId).orElseGet(User::new);
        profile.setUserId(userId);
        profile.setEmail(email);
        profile.setName(name.trim());
        profile.setAbout(about);
        return userRepository.save(profile);
    }

    @Override
    public User updateUser(String userId, User user) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with given id is not available !! : " + userId));
        existing.setName(user.getName());
        existing.setEmail(user.getEmail());
        existing.setAbout(user.getAbout());
        return userRepository.save(existing);
    }

    @Override
    public void deleteUser(String userId) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User with given id is not available !! : " + userId));
        userRepository.delete(existing);
    }

    //get single user
    @Override
    public User getUser(String userId) {
      //get user from database with the help of repository
      User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User with given id is not available !! : "+userId));
      //fetch rating of above user from RATING-SERVICE
        //http://localhost:8083/ratings/users/7ed6e016-819c-404a-9d59-b8c81e6aa243

      Rating[] ratingsOfUser= restTemplate.getForObject("http://RATING-SERVICE/ratings/users/"+ user.getUserId(), Rating[].class);
      logger.info("{}",ratingsOfUser);

      List<Rating> ratings = ratingsOfUser == null
              ? List.of()
              : Arrays.stream(ratingsOfUser).toList();

      List<Rating> ratingList= ratings.stream().map(rating -> {
          //api call to hotel service to get the hotel
       //ResponseEntity<Hotel> forEntity= restTemplate.getForEntity("http://HOTEL-SERVICE/hotels/"+ rating.getHotelId(), Hotel.class);
       //Hotel hotel=forEntity.getBody();
          Hotel hotel = hotelService.getHotel(rating.getHotelId());
       //logger.info("response status code:{} ",forEntity.getStatusCode());

       //set the hotel to rating
         rating.setHotel(hotel);
       //return the rating
       return rating;
      }).collect(Collectors.toList());

      user.setRatings(ratingList);

      return user;
    }
}
