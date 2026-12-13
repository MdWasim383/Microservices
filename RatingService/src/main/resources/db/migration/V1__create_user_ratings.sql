CREATE TABLE user_ratings (
    rating_id VARCHAR(255) NOT NULL,
    user_id VARCHAR(255) NOT NULL,
    hotel_id VARCHAR(255) NOT NULL,
    rating VARCHAR(255) NOT NULL,
    feedback VARCHAR(2000),
    PRIMARY KEY (rating_id)
);
