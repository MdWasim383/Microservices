# Microservices Demo – Hotel Management & Reservation System

A Spring Boot Microservices-based Hotel Management System featuring JWT authentication, role-based authorization, hotel management, room inventory, date-based reservations, ratings, and centralized API Gateway routing.

The application follows a distributed microservices architecture with service discovery, centralized routing, independent databases, and a React-based frontend.

## 1. Project Overview

The system consists of multiple independent services responsible for authentication, user management, hotel management, ratings, and API routing.

### Key Features

- JWT-based authentication and authorization.
- Role-based access control (ADMIN and USER).
- Secure user registration and login.
- Centralized API Gateway.
- Service discovery using Netflix Eureka.
- Hotel and room inventory management.
- Date-based room availability checking.
- Reservation lifecycle management.
- Physical room assignment and occupancy tracking.
- Hotel ratings and reviews.
- Pagination and sorting support.
- Database versioning using Flyway.
- Frontend integration with backend microservices.

## 2. Microservices Architecture

| Service | Port | Responsibility |
|---|---:|---|
| API Gateway | 8084 | Centralized routing and JWT validation |
| Auth Service | 8086 | Authentication, JWT generation and account management |
| Config Server | 8085 | Centralized configuration |
| Service Registry | 8761 | Eureka service discovery |
| User Service | 8081 | User profile management |
| Hotel Service | 8082 | Hotel, room inventory and reservations |
| Rating Service | 8083 | Hotel ratings and reviews |
| Frontend | 5173 | User and administrator interface |

*Note: Configure the remaining service ports according to their application configuration.*

## 3. Technology Stack

### Backend
- Java 17
- Spring Boot
- Spring Cloud
- Spring Security
- Spring Data JPA
- Hibernate
- Spring Web
- Spring Cloud Gateway
- Netflix Eureka
- JWT Authentication
- Resilience4j

### Database
- MySQL 8
- Flyway Database Migration
- Hibernate Schema Validation

### Frontend
- React
- JavaScript
- REST API Integration

### Development Tools
- IntelliJ IDEA
- Apache Maven
- Git and GitHub
- Postman
- MySQL Workbench

## 4. Authentication & Authorization

The Auth Service manages user authentication and account management using JWT.

### Authentication Features

- User registration and login.
- JWT access token generation.
- Token validation through the API Gateway.
- Role-based access control.
- Administrator account initialization.
- Authenticated account information through `/auth/me`.

### User Roles

| Role | Permissions |
|---|---|
| ADMIN | User profile access, hotel management, room management, ratings management and reservation administration |
| USER | Hotel browsing, rating submission and personal reservation management |

Public registration always assigns the `USER` role. Clients must never provide a role during registration.

### Authentication Endpoints

**Register User**

`POST /auth/register`

```json
{
  "email": "user@example.com",
  "password": "a-long-password"
}
```

**User Login**

`POST /auth/login`

```json
{
  "email": "user@example.com",
  "password": "a-long-password"
}
```

**Get Authenticated Account**

`GET /auth/me`

Protected endpoints require the following HTTP header:

```http
Authorization: Bearer <accessToken>
```

Access tokens expire after 15 minutes.

## 5. Environment Configuration

The Auth Service runs on port `8086`.

Create the authentication database before starting the service:

```sql
CREATE DATABASE auth_db;
```

### Required Environment Variables

| Variable | Description |
|---|---|
| `JWT_SECRET` | Shared JWT signing secret (minimum 32 bytes) |
| `AUTH_DB_URL` | Authentication database URL |
| `AUTH_DB_USERNAME` | MySQL username |
| `AUTH_DB_PASSWORD` | MySQL password |
| `AUTH_ADMIN_EMAIL` | Initial administrator email |
| `AUTH_ADMIN_PASSWORD` | Initial administrator password |
| `FRONTEND_ALLOWED_ORIGIN` | Permitted frontend origin |

The same `JWT_SECRET` must be configured in all five secured services:

- AuthService
- ApiGateway
- UserService
- HotelService
- RatingService

All services must use exactly the same secret.

### Windows PowerShell Configuration

Set the administrator bootstrap values before starting AuthService:

```powershell
$env:AUTH_ADMIN_EMAIL = "admin@example.com"
$env:AUTH_ADMIN_PASSWORD = "<your-unique-password>"
$env:JWT_SECRET = "<your-random-secret-of-at-least-32-bytes>"

mvn -pl AuthService spring-boot:run
```

Configure database credentials using the corresponding environment variables.

<<<<<<< HEAD
The administrator password must contain 12–72 UTF-8 bytes.

The bootstrap process creates an ADMIN account only if the configured email is not already registered. If the email already belongs to a USER, use another unused email address.
=======
Password recovery uses one-time email links. Configure SMTP for AuthService and set `PASSWORD_RESET_MAIL_ENABLED=true`; until enabled, the frontend reports that recovery is unavailable. For example, set `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`, and `MAIL_FROM` to match your SMTP provider, and set `FRONTEND_URL` to the frontend origin (default `http://localhost:5173`). Optional `PASSWORD_RESET_EXPIRY_SECONDS` and `PASSWORD_RESET_COOLDOWN_SECONDS` default to 1800 and 60. Never commit SMTP credentials.

HotelService can email guests after a booking is confirmed or cancelled, and after check-in. Set `BOOKING_EMAIL_NOTIFICATIONS_ENABLED=true` and configure the same SMTP variables for HotelService; notifications are disabled by default. Guest email addresses are snapshotted from the authenticated account when a booking is created. Existing bookings without a saved guest email will not receive these messages. Delivery happens after the booking transaction commits, so email errors do not undo a booking. The latest notification state is stored as `PENDING`, `SENT`, `FAILED`, `DISABLED`, or `NO_EMAIL` and shown in My trips and the administrator Bookings table.

After a guest registers or signs in through the frontend, the frontend creates their User Service profile using the authenticated account ID. The profile is then visible in the administrator's Users tab and the same account ID is used for guest ratings and reservations. Existing accounts without a profile are provisioned the next time they sign in.

Guest ratings display the reviewer's profile name. The public `GET /users/{userId}/display-name` endpoint returns only the account ID and display name for rating attribution; full user profiles remain administrator-only.

Use `POST /auth/register` or `POST /auth/login` through the gateway with JSON `{ "email": "name@example.com", "password": "a-long-password" }`. Include the returned token on protected routes as `Authorization: Bearer <accessToken>`. Access tokens expire after 15 minutes. Hotel and rating reads are public; all user routes and all write operations require the `ADMIN` role. `GET /auth/me` returns the authenticated account.
>>>>>>> develop

**Important Security Notes**

- Never commit passwords or JWT secrets to GitHub.
- Use a strong, randomly generated JWT secret.
- Keep the JWT secret identical across all secured services.
- Restrict `FRONTEND_ALLOWED_ORIGIN` to the actual frontend origin outside local development.

## 6. User Management

After a guest registers or signs in through the frontend:

1. AuthService authenticates the account.
2. The frontend receives the JWT access token.
3. The frontend creates the corresponding User Service profile using the authenticated account ID.
4. The profile becomes visible in the administrator's Users tab.
5. The same account ID is used for ratings and reservations.

<<<<<<< HEAD
Existing accounts without a user profile are provisioned the next time they sign in.
=======
- Administrators create room types with guest capacity, room count, and nightly price using `POST /hotels/{hotelId}/rooms`; public clients can list them with `GET /hotels/{hotelId}/rooms`.
- `GET /hotels/{hotelId}/rooms/availability?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=2` returns available and reserved rooms for each matching room type.
- Signed-in accounts request a reservation with `POST /hotels/bookings` and `{ "roomTypeId": "...", "checkIn": "YYYY-MM-DD", "checkOut": "YYYY-MM-DD", "guests": 2, "rooms": 1 }`.
- Pending, confirmed, and checked-in reservations hold inventory. Guests can see their reservations with `GET /hotels/bookings/mine` and cancel before check-in with `DELETE /hotels/bookings/{bookingId}`. Administrators can list all bookings, confirm pending bookings, and cancel pending or confirmed bookings using `PUT /hotels/bookings/{bookingId}/status` with `{ "status": "CONFIRMED" }` or `{ "status": "CANCELLED" }`. Confirmation assigns numbered physical rooms for the reserved dates.
- Administrators use `POST /hotels/bookings/{bookingId}/check-in` during the booked stay and `POST /hotels/bookings/{bookingId}/check-out` on or after the check-out date. These transition confirmed bookings to `CHECKED_IN` and then `CHECKED_OUT`; check-in marks rooms occupied, while checkout moves them to cleaning until housekeeping marks them available. `POST /hotels/bookings/{bookingId}/assign-rooms` assigns unassigned legacy confirmed bookings. Invalid transitions and overlapping room assignments are rejected.
- `GET /hotels/bookings/occupancy` returns today's arrivals/departures, occupied room count, and physical room inventory/status. The frontend exposes the same data in the administrator's Occupancy tab. Numbered physical rooms are generated from each room type's configured inventory.
- `PUT /hotels/physical-rooms/{roomId}/status` lets administrators manage housekeeping using `{ "status": "CLEANING" }`, `{ "status": "AVAILABLE" }`, or `{ "status": "MAINTENANCE" }`. Checkout moves occupied rooms to `CLEANING`; staff mark them `AVAILABLE` once clean. Maintenance completion moves rooms to cleaning before they can return to service. Occupied rooms and rooms assigned to upcoming bookings cannot be taken out of service, and non-available rooms are excluded from booking inventory.
- HotelService migrations V1-V8 create the hotel, inventory, booking, physical-occupancy, guest-email, and email-status schema. V3 backfills numbered rooms for existing inventory; V5 strengthens booking integrity, V6 adds cleaning and maintenance room states, V7 adds the optional guest email snapshot, and V8 tracks the latest notification status. Existing confirmed bookings remain valid; admins can assign their physical rooms from the Bookings tab before check-in.
- Hotels without configured room types cannot accept bookings. An administrator must open the hotel details in the frontend and add at least one room type before availability can be searched.
>>>>>>> develop

User routes require ADMIN authorization.

<<<<<<< HEAD
## 7. Hotel Management
=======
Reservations do not include payment processing. Pending reservations hold aggregate inventory without a physical room; confirming a booking assigns physical rooms for its date range. The occupancy and housekeeping status reflects the check-in/check-out and staff actions; it is not connected to door locks or external property-management systems.
>>>>>>> develop

HotelService manages hotel information, room types, room inventory, and reservations.

### Hotel Management

Administrators can create and manage hotel records.

Public clients can browse hotel information.

### Room Type Management

Administrators create room types using:

`POST /hotels/{hotelId}/rooms`

Example:

```json
{
  "capacity": 2,
  "roomCount": 10,
  "nightlyPrice": 2500
}
```

The request fields represent guest capacity, inventory count, and nightly price.

Public clients can retrieve room types using:

`GET /hotels/{hotelId}/rooms`

Hotels without configured room types cannot accept reservations.

At least one room type must be configured before checking availability.

## 8. Room Availability

The system supports date-based room availability checking.

**Endpoint**

`GET /hotels/{hotelId}/rooms/availability`

Example:

```http
GET /hotels/1/rooms/availability?checkIn=2026-12-20&checkOut=2026-12-23&guests=2
```

The response provides available and reserved rooms for each matching room type.

Availability considers the requested stay dates, guest capacity, and existing inventory reservations.

## 9. Reservation Management

Authenticated users can request hotel reservations.

### Create Reservation

`POST /hotels/bookings`

Example:

```json
{
  "roomTypeId": "ROOM_TYPE_ID",
  "checkIn": "2026-12-20",
  "checkOut": "2026-12-23",
  "guests": 2,
  "rooms": 1
}
```

### Reservation Lifecycle

The supported reservation statuses are:

- PENDING
- CONFIRMED
- CHECKED_IN
- CHECKED_OUT
- CANCELLED

### Guest Operations

| Operation | Endpoint |
|---|---|
| View personal bookings | `GET /hotels/bookings/mine` |
| Cancel reservation | `DELETE /hotels/bookings/{bookingId}` |

Guests can cancel their reservations before check-in.

### Administrator Operations

| Operation | Endpoint |
|---|---|
| View all bookings | `GET /hotels/bookings` |
| Update booking status | `PUT /hotels/bookings/{bookingId}/status` |
| Check-in guest | `POST /hotels/bookings/{bookingId}/check-in` |
| Check-out guest | `POST /hotels/bookings/{bookingId}/check-out` |
| Assign physical rooms | `POST /hotels/bookings/{bookingId}/assign-rooms` |
| View occupancy | `GET /hotels/bookings/occupancy` |

### Confirm Reservation

`PUT /hotels/bookings/{bookingId}/status`

```json
{
  "status": "CONFIRMED"
}
```

### Cancel Reservation

```json
{
  "status": "CANCELLED"
}
```

### Reservation and Room Assignment Workflow

1. Guest submits a reservation request.
2. The reservation is created with PENDING status.
3. Pending reservations hold aggregate room inventory.
4. Administrator confirms the reservation.
5. The system assigns numbered physical rooms for the reserved dates.
6. Administrator checks in the guest during the booked stay.
7. On or after the checkout date, administrator checks out the guest.
8. The assigned rooms are released for future reservations.

Invalid reservation transitions and overlapping physical room assignments are rejected.

Existing confirmed bookings remain valid. Administrators can assign physical rooms to legacy confirmed bookings before check-in.

## 10. Occupancy Management

HotelService provides an occupancy endpoint:

`GET /hotels/bookings/occupancy`

It returns:

- Today's arrivals.
- Today's departures.
- Occupied room count.
- Physical room inventory.
- Physical room status.

The administrator frontend provides the same information through the Occupancy tab.

Numbered physical rooms are generated from each room type's configured inventory.

Room occupancy is managed through check-in and check-out operations.

**Note:** The occupancy system is not integrated with door locks or external Property Management Systems (PMS).

## 11. Rating Service

RatingService manages hotel ratings and reviews.

### Rating Features

- Public hotel rating browsing.
- Authenticated rating submission.
- JWT-based reviewer identity.
- Administrator-only rating updates and deletions.
- User and hotel reference validation.

### Submit Rating

`POST /ratings`

Signed-in users can submit ratings.

The service obtains the reviewer account ID from the JWT rather than accepting an arbitrary reviewer identity from the client.

### Reference Validation

Before saving or updating a rating, the service verifies that the referenced user and hotel exist.

The remaining reference checks use:

```http
GET /users/{userId}/exists
GET /hotels/{hotelId}/exists
```

If either referenced service is unavailable, RatingService returns `503 Service Unavailable` rather than saving a rating with unchecked references.

Rating updates and deletions remain administrator-only.

## 12. Pagination and Sorting

The User, Hotel and Rating services retain their existing unpaged collection endpoints for compatibility.

Paginated alternatives are available:

| Service | Endpoint |
|---|---|
| User Service | `GET /users/paged` |
| Hotel Service | `GET /hotels/paged` |
| Rating Service | `GET /ratings/paged` |
| Rating Service | `GET /ratings/users/{userId}/paged` |
| Rating Service | `GET /ratings/hotels/{hotelId}/paged` |

### Pagination Parameters

Pagination uses standard Spring Data paging parameters.

Example:

```http
GET /hotels/paged?page=0&size=10&sort=name,asc
```

- Page numbering starts at zero.
- Default page size is 20.
- Maximum page size is 100.
- Sorting supports standard Spring Data sort parameters.

### Paginated Response Structure

```json
{
  "content": [],
  "page": 0,
  "size": 10,
  "totalElements": 100,
  "totalPages": 10,
  "first": true,
  "last": false
}
```

## 13. Database Management

Flyway manages database schema creation and versioning.

Migration files are maintained independently within each service:

```text
src/main/resources/db/migration/
```

### HotelService Migrations

- V1: Creates the initial hotel schema.
- V2: Creates room inventory and booking schema.
- V3: Introduces physical occupancy schema and backfills numbered rooms for existing inventory.

### Database Configuration

- Flyway owns schema creation for new databases.
- Hibernate validates the existing schema during startup.
- Existing non-empty databases are baselined at version 1.
- Existing databases must already match the corresponding entity schema.

Avoid manually changing production database schemas outside the migration process.

## 14. Running the Application

### Prerequisites

Make sure the following are installed:

- Java 17 or later compatible JDK.
- Apache Maven.
- MySQL 8.
- Node.js and npm for the frontend.
- IntelliJ IDEA (recommended).
- Git.

### Step 1: Clone Repository

```bash
git clone <your-github-repository-url>
```

```bash
cd Microservices
```

### Step 2: Configure MySQL

Create the required databases and configure the database connection properties for each service.

For AuthService:

```sql
CREATE DATABASE auth_db;
```

### Step 3: Configure Environment Variables

Set the required database credentials, JWT secret, administrator bootstrap credentials, and frontend origin.

Ensure that all five secured services use the same JWT secret.

### Step 4: Start Backend Services

Start the services in the appropriate dependency order:

1. ConfigServer
2. ServiceRegistry
3. AuthService
4. UserService
5. HotelService
6. RatingService
7. ApiGateway

Start each service using IntelliJ IDEA or Maven.

Example:

```bash
mvn -pl AuthService spring-boot:run
```

For other services, use their respective Maven module names.

### Step 5: Start Frontend

Navigate to the frontend directory:

```bash
cd frontend
```

Install dependencies:

```bash
npm install
```

Start the development server:

```bash
npm run dev
```

The frontend runs on port 5173 when configured with the default development setup.

### Step 6: Access the Application

Open the frontend in your browser:

```text
http://localhost:5173
```

Use the configured administrator credentials with Admin Sign In to access administrative functionality.

## 15. Security and Access Control Summary

| Functionality | Access |
|---|---|
| User Registration | Public |
| User Login | Public |
| Authenticated Account | Authenticated |
| Hotel Browsing | Public |
| Room Browsing | Public |
| Room Availability | Public |
| Hotel Ratings Browsing | Public |
| Rating Submission | Authenticated |
| User Profile Routes | ADMIN |
| Hotel Write Operations | ADMIN |
| Room Inventory Management | ADMIN |
| Rating Updates and Deletions | ADMIN |
| Reservation Administration | ADMIN |
| Personal Reservations | Authenticated User |

## 16. Important Business Rules

- Public registration always creates a USER account.
- JWT access tokens expire after 15 minutes.
- All secured services must share the same JWT secret.
- All user routes and data write operations require ADMIN authorization, except the explicitly authenticated guest rating and reservation operations.
- Guest rating identity is extracted from the JWT.
- Pending, confirmed and checked-in reservations hold inventory.
- Pending reservations do not receive physical room assignments.
- Confirmation assigns numbered physical rooms.
- Checkout releases assigned rooms.
- Invalid booking transitions and overlapping room assignments are rejected.
- Reservations do not include payment processing.
- Hotels without room types cannot accept bookings.

## 17. Future Enhancements

Potential enhancements for future versions include:

- Online payment gateway integration.
- Email and SMS reservation notifications.
- Advanced hotel search and filtering.
- Automated reservation reminders.
- Centralized monitoring and distributed tracing.
- Docker-based deployment.
- CI/CD pipeline integration.
- Cloud deployment.

---

## Author

**Md Wasim**

Java Backend Developer | Spring Boot | Microservices

**Core Technologies:** Java, Spring Boot, Spring Cloud, Microservices, MySQL, Kafka, Hibernate, REST APIs.

---

*This project demonstrates microservices architecture, secure authentication, distributed service communication, database migration management, hotel inventory management, and reservation lifecycle handling.*
