# Microservices Project

A **Spring Boot-based Microservices Architecture** project demonstrating how multiple independent services can communicate with each other through a centralized **API Gateway** and **Service Registry**.

The project is designed to understand and implement the core concepts of microservices development, including **service discovery, API Gateway, inter-service communication, REST APIs, database integration, fault handling, and distributed application architecture**.

---

## 📌 Project Overview

This project consists of multiple Spring Boot microservices that work together to provide a distributed application architecture.

Instead of developing the entire application as a single monolithic application, the system is divided into smaller, independently manageable services.

Each service is responsible for a specific business functionality and can be developed, deployed, and maintained independently.

### Architecture Components

```text
                         ┌─────────────────────┐
                         │      Client         │
                         │  Browser / Postman  │
                         └──────────┬──────────┘
                                    │
                                    ▼
                         ┌─────────────────────┐
                         │    API Gateway      │
                         │   Spring Cloud      │
                         │      Gateway        │
                         └──────────┬──────────┘
                                    │
                   ┌────────────────┼────────────────┐
                   │                │                │
                   ▼                ▼                ▼
          ┌────────────────┐ ┌──────────────┐ ┌────────────────┐
          │  User Service  │ │Hotel Service │ │Rating Service  │
          │                │ │              │ │                │
          └────────────────┘ └──────────────┘ └────────────────┘
                   │                │                │
                   └────────────────┼────────────────┘
                                    │
                                    ▼
                         ┌─────────────────────┐
                         │   Service Registry  │
                         │    Eureka Server    │
                         └─────────────────────┘
```

---

# 🚀 Features

* Microservices-based application architecture
* Independent services for different business domains
* Centralized API Gateway
* Service discovery using Eureka
* RESTful APIs
* Inter-service communication
* Spring Boot-based services
* Database integration
* Exception handling
* Centralized routing through API Gateway
* Service registration and discovery
* Scalable and maintainable application structure
* Easy testing using Postman
* Suitable for learning distributed systems and Spring Cloud

---

# 🏗️ Project Structure

```text
Microservices/
│
├── ApiGateway/
│   └── ApiGateway/
│
├── HotelService/
│   └── HotelService/
│
├── RatingService/
│   └── RatingService/
│
├── ServiceRegistry/
│   └── ServiceRegistry/
│
├── UserService/
│   └── UserService/
│
└── README.md
```

---

# 🧩 Microservices

## 1. API Gateway

The **API Gateway** acts as the single entry point for clients.

Instead of clients communicating directly with every microservice, requests are sent to the API Gateway, which forwards them to the appropriate service.

### Responsibilities

* Route incoming requests
* Provide a single entry point to the application
* Hide internal service locations from clients
* Forward requests to appropriate microservices
* Integrate with service discovery
* Provide a centralized location for cross-cutting concerns

### Example

Instead of calling:

```text
http://localhost:8081/users
http://localhost:8082/hotels
http://localhost:8083/ratings
```

the client can communicate through:

```text
http://localhost:<gateway-port>/users
http://localhost:<gateway-port>/hotels
http://localhost:<gateway-port>/ratings
```

The API Gateway determines where each request should be forwarded.

---

# 2. Service Registry

The **Service Registry** is responsible for maintaining information about all available microservices.

This project uses **Netflix Eureka** for service discovery.

Each microservice registers itself with the Eureka Server when it starts.

### Responsibilities

* Register microservices
* Maintain service information
* Enable service discovery
* Prevent services from being tightly coupled to fixed hostnames and ports
* Help the API Gateway locate services dynamically

### Service Registration Flow

```text
User Service ───────┐
Hotel Service ──────┤
Rating Service ─────┼──────► Eureka Server
API Gateway ────────┘
```

Once registered, services can discover one another using their registered service names.

---

# 3. User Service

The **User Service** manages user-related functionality.

It is responsible for handling user information and user-related operations.

### Typical responsibilities

* Create users
* Retrieve user information
* Update user information
* Delete users
* Manage user-related data
* Communicate with other services when required

Example endpoint structure:

```text
GET     /users
GET     /users/{userId}
POST    /users
PUT     /users/{userId}
DELETE  /users/{userId}
```

> The exact endpoints depend on the controllers implemented in the project.

---

# 4. Hotel Service

The **Hotel Service** manages hotel-related information.

It is responsible for storing and retrieving hotel details and providing hotel-related APIs.

### Typical responsibilities

* Create hotel information
* Retrieve hotel details
* Update hotel information
* Delete hotel information
* Manage hotel-related data
* Provide hotel information to other services

Example endpoint structure:

```text
GET     /hotels
GET     /hotels/{hotelId}
POST    /hotels
PUT     /hotels/{hotelId}
DELETE  /hotels/{hotelId}
```

> The exact endpoints depend on the controllers implemented in the project.

---

# 5. Rating Service

The **Rating Service** manages ratings associated with users and hotels.

This service can be used to store ratings and reviews submitted by users for hotels.

### Typical responsibilities

* Create ratings
* Retrieve ratings
* Retrieve ratings for a particular user
* Retrieve ratings for a particular hotel
* Update ratings
* Delete ratings
* Provide rating information to other services

Example endpoint structure:

```text
GET     /ratings
GET     /ratings/{ratingId}
POST    /ratings
PUT     /ratings/{ratingId}
DELETE  /ratings/{ratingId}
```

It can also support operations such as:

```text
GET /ratings/users/{userId}
GET /ratings/hotels/{hotelId}
```

> The exact endpoint paths depend on the implementation.

---

# 🔄 Inter-Service Communication

One of the important concepts demonstrated by this project is communication between independent microservices.

For example:

```text
             User Service
                  │
                  │
                  ▼
            Rating Service
                  │
                  │
                  ▼
            Hotel Service
```

A user may have multiple ratings, and each rating may belong to a particular hotel.

Therefore, when retrieving user information, the application can communicate with the Rating Service to retrieve the user's ratings.

Similarly, the Rating Service can communicate with the Hotel Service to retrieve hotel information.

This demonstrates how independent microservices can work together to provide a complete business response.

---

# 🔍 Service Discovery

Without service discovery, services would need to know the fixed IP address and port of every other service.

For example:

```text
http://localhost:8082
http://localhost:8083
```

This creates tight coupling.

With Eureka Service Discovery, services can communicate using logical service names.

```text
USER-SERVICE
HOTEL-SERVICE
RATING-SERVICE
```

The Eureka Server maintains the mapping between service names and their actual network locations.

```text
USER-SERVICE    → localhost:8081
HOTEL-SERVICE   → localhost:8082
RATING-SERVICE  → localhost:8083
```

This makes the architecture more flexible and scalable.

---

# 🌐 API Gateway Flow

A typical request flows through the system as follows:

```text
Client
  │
  ▼
API Gateway
  │
  ├──────────────► User Service
  │
  ├──────────────► Hotel Service
  │
  └──────────────► Rating Service
```

The Gateway uses service discovery to locate the appropriate service.

For example:

```text
Client
  │
  │ GET /users/1
  ▼
API Gateway
  │
  │ USER-SERVICE
  ▼
User Service
  │
  ▼
Response
  │
  ▼
API Gateway
  │
  ▼
Client
```

---

# 🛠️ Technologies Used

| Technology           | Purpose                         |
| -------------------- | ------------------------------- |
| Java                 | Programming language            |
| Spring Boot          | Microservice development        |
| Spring Web           | REST API development            |
| Spring Cloud         | Microservices infrastructure    |
| Spring Cloud Gateway | API Gateway                     |
| Netflix Eureka       | Service Discovery               |
| Spring Data JPA      | Database interaction            |
| Hibernate            | ORM                             |
| MySQL                | Relational database             |
| Maven                | Dependency management and build |
| Postman              | API testing                     |
| Git                  | Version control                 |
| GitHub               | Source code hosting             |

---

# 📋 Prerequisites

Before running the project, make sure the following are installed:

### Java

Java 17 or later.

Check your Java version:

```bash
java -version
```

### Maven

Check Maven:

```bash
mvn -version
```

### MySQL

Install MySQL and make sure the MySQL server is running.

Check your database connection before starting the services.

### Git

```bash
git --version
```

---

# ⚙️ Configuration

Each microservice contains its own configuration.

Typical Spring Boot configuration files are:

```text
application.properties
```

or

```text
application.yml
```

Database configuration generally contains:

```properties
spring.datasource.url=jdbc:mysql://localhost:3306/<database-name>
spring.datasource.username=<username>
spring.datasource.password=<password>
```

Update these values according to your local MySQL configuration.

> Do not commit real database passwords, API keys, tokens, or other credentials to GitHub.

---

# ▶️ How to Run the Project

The services should generally be started in the following order.

## Step 1 — Start Service Registry

Navigate to:

```text
ServiceRegistry/ServiceRegistry
```

Run:

```bash
mvn spring-boot:run
```

Or run the main Spring Boot application from your IDE.

The Eureka Server should start first because the other services use it for service discovery.

---

## Step 2 — Start User Service

Navigate to:

```text
UserService/UserService
```

Run:

```bash
mvn spring-boot:run
```

The User Service will register itself with Eureka.

---

## Step 3 — Start Hotel Service

Navigate to:

```text
HotelService/HotelService
```

Run:

```bash
mvn spring-boot:run
```

The Hotel Service will register itself with Eureka.

---

## Step 4 — Start Rating Service

Navigate to:

```text
RatingService/RatingService
```

Run:

```bash
mvn spring-boot:run
```

The Rating Service will register itself with Eureka.

---

## Step 5 — Start API Gateway

Navigate to:

```text
ApiGateway/ApiGateway
```

Run:

```bash
mvn spring-boot:run
```

The API Gateway will register with the Service Registry and route requests to the appropriate services.

---

# 🧪 Testing the Application

You can use **Postman** to test the REST APIs.

A typical testing sequence is:

### 1. Create a User

```http
POST /users
```

Example request:

```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "about": "Software Developer"
}
```

### 2. Create a Hotel

```http
POST /hotels
```

Example:

```json
{
  "name": "Grand Hotel",
  "location": "New Delhi",
  "about": "A comfortable hotel"
}
```

### 3. Create a Rating

```http
POST /ratings
```

Example:

```json
{
  "userId": 1,
  "hotelId": 1,
  "rating": 5,
  "feedback": "Excellent hotel and service."
}
```

### 4. Retrieve User Information

```http
GET /users/{userId}
```

The User Service can retrieve the corresponding user information and, depending on the implementation, related rating information.

---

# 📁 Typical Spring Boot Structure

Each microservice follows a layered architecture similar to:

```text
src/
└── main/
    ├── java/
    │   └── com/
    │       └── hotel/
    │           ├── controller/
    │           ├── service/
    │           ├── repository/
    │           ├── entities/
    │           └── exception/
    │
    └── resources/
        └── application.properties
```

The exact package structure may differ between services.

---

# 🧱 Layered Architecture

The services follow the common Spring Boot layered architecture.

```text
Controller
    │
    ▼
Service
    │
    ▼
Repository
    │
    ▼
Database
```

### Controller Layer

Handles HTTP requests and responses.

### Service Layer

Contains business logic.

### Repository Layer

Handles database operations using Spring Data JPA.

### Entity Layer

Represents database tables using JPA entities.

---

# 🔗 Relationship Between Services

The project demonstrates a distributed data relationship.

Conceptually:

```text
User
 │
 │ 1
 │
 ├───────────────*
 │
Rating
 │
 │ *
 │
 └───────────────1
                 │
                Hotel
```

A user can have multiple ratings.

A hotel can receive multiple ratings.

A rating connects a user with a hotel.

This allows the system to build a complete response by combining information from multiple microservices.

---

# 🛡️ Exception Handling

The application can handle situations such as:

* Requested user does not exist
* Requested hotel does not exist
* Rating does not exist
* Invalid request data
* Database errors
* Service communication failures

A typical response may contain information such as:

```json
{
  "message": "User with given id is not available",
  "success": false,
  "status": "NOT_FOUND"
}
```

The exact response format depends on the exception-handling implementation of each service.

---

# 📈 Advantages of This Architecture

### Scalability

Individual services can be scaled independently.

For example, if the Rating Service receives significantly more traffic, additional instances of the Rating Service can be deployed without scaling the entire application.

### Maintainability

Each service has a focused responsibility.

```text
User Service    → Users
Hotel Service   → Hotels
Rating Service  → Ratings
```

### Independent Deployment

Each service can potentially be built and deployed independently.

### Fault Isolation

Problems in one service do not necessarily require the entire application to be stopped.

### Service Discovery

Eureka allows services to locate each other dynamically.

### Centralized Routing

The API Gateway provides a single entry point for clients.

---

# 🔮 Future Improvements

The project can be extended with additional microservices and infrastructure components.

Possible improvements include:

* [ ] Add Spring Cloud Config Server
* [ ] Add centralized configuration management
* [ ] Add Resilience4j Circuit Breaker
* [ ] Add Retry and Timeout mechanisms
* [ ] Add distributed tracing
* [ ] Add centralized logging
* [ ] Add Docker support
* [ ] Add Docker Compose
* [ ] Add Kubernetes deployment
* [ ] Add Spring Security
* [ ] Add JWT-based authentication
* [ ] Add role-based authorization
* [ ] Add API documentation using Swagger/OpenAPI
* [ ] Add automated unit tests
* [ ] Add integration tests
* [ ] Add CI/CD using GitHub Actions
* [ ] Add monitoring using Actuator and Prometheus
* [ ] Add Grafana dashboards
* [ ] Add load testing using JMeter
* [ ] Implement centralized error handling
* [ ] Implement rate limiting at the API Gateway

---

# 🧪 Learning Objectives

This project helps demonstrate practical knowledge of:

* Microservices architecture
* Spring Boot
* Spring Cloud
* REST API development
* API Gateway
* Service Discovery
* Netflix Eureka
* Inter-service communication
* Spring Data JPA
* Hibernate
* MySQL
* Maven
* Distributed application design
* Exception handling
* API testing

---

# 💡 What I Learned

Through this project, I learned how to divide a large application into smaller independent services and make those services communicate with each other.

The project also provided practical experience with:

* Designing microservices
* Creating REST APIs
* Registering services with Eureka
* Discovering services dynamically
* Configuring an API Gateway
* Communicating between services
* Working with databases
* Handling service-level exceptions
* Testing APIs using Postman
* Managing a multi-module project using Git and GitHub

---

# 📸 Architecture

```text
                       ┌───────────────────┐
                       │      CLIENT       │
                       │ Browser / Postman │
                       └─────────┬─────────┘
                                 │
                                 ▼
                       ┌───────────────────┐
                       │    API GATEWAY    │
                       └─────────┬─────────┘
                                 │
                ┌────────────────┼────────────────┐
                │                │                │
                ▼                ▼                ▼
       ┌────────────────┐ ┌──────────────┐ ┌────────────────┐
       │  USER SERVICE  │ │HOTEL SERVICE │ │ RATING SERVICE │
       └───────┬────────┘ └──────┬───────┘ └───────┬────────┘
               │                 │                 │
               │                 │                 │
               └─────────────────┼─────────────────┘
                                 │
                                 ▼
                       ┌───────────────────┐
                       │  SERVICE REGISTRY │
                       │      EUREKA       │
                       └───────────────────┘
```

---

# 📂 Repository

This repository contains the following services:

```text
ApiGateway
HotelService
RatingService
ServiceRegistry
UserService
```

Each service is maintained as an independent Spring Boot application.

---

# 🤝 Contributing

Contributions, suggestions, and improvements are welcome.

To contribute:

```bash
# Clone the repository
git clone https://github.com/MdWasim383/Microservices.git

# Move into the project
cd Microservices

# Create a new branch
git checkout -b feature/new-feature

# Make your changes

# Commit your changes
git add .
git commit -m "Add new feature"

# Push the branch
git push origin feature/new-feature
```

Then create a Pull Request on GitHub.

---

# 👨‍💻 Author

**Md Wasim**

GitHub:
https://github.com/MdWasim383

---

# ⭐ Support

If you find this project useful for learning **Spring Boot and Microservices**, consider giving the repository a ⭐ on GitHub.

---

## 📜 License

This project is intended for educational and learning purposes.
