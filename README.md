# Microservices Project

A **Hotel Management Microservices System** built using Spring Boot. The project is divided into independent services for better scalability, maintainability, and service communication.

## Services

* **User Service** – Manages users and user-related operations.
* **Hotel Service** – Handles hotel and room management.
* **Rating Service** – Manages hotel ratings and reviews.
* **API Gateway** – Provides a single entry point for all microservices.
* **Service Registry** – Handles service discovery using Eureka.

## Tech Stack

* **Java 17**
* **Spring Boot **
* **Spring Cloud**
* **Spring Cloud Gateway**
* **Netflix Eureka**
* **Spring Data JPA / Hibernate**
* **MySQL**
* **REST APIs**
* **Maven**
* **Git & GitHub**

## Architecture

```text
Client
   ↓
API Gateway
   ↓
Service Registry (Eureka)
   ↓
 ┌──────────────┬──────────────┬──────────────┐
 │ User Service │ Hotel Service│ Rating Service│
 └──────────────┴──────────────┴──────────────┘
```

## Purpose

This project demonstrates **microservices architecture, service discovery, API Gateway routing, RESTful communication, and database integration** using the Spring Boot ecosystem.
