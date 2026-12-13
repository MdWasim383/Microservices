# Stayfinder frontend

This dependency-free browser app is the first frontend MVP for the microservices project. It uses the API Gateway at `http://localhost:8084` by default.

## Run locally

Start the backend services, then from the repository root run:

```powershell
python -m http.server 5173 --directory frontend
```

Open [http://localhost:5173](http://localhost:5173). To use another Gateway address, change `apiBaseUrl` in `config.js`. If the frontend uses a different origin, set `FRONTEND_ALLOWED_ORIGIN` for ApiGateway to that exact origin and restart the Gateway.

## Included

- Public paginated hotel browsing, room-type details, and date-specific room availability.
- Date-based reservation requests, personal trip history, guest cancellation, and administrator confirmation/cancellation.
- Individual numbered-room assignments, administrator check-in/check-out actions, and a live occupancy dashboard.
- Signed-in guest ratings; administrators retain edit/delete controls.
- Account registration and sign-in through `/auth/register` and `/auth/login`.
- Guest profiles are automatically provisioned on registration or next sign-in and appear in the administrator's Users section.
- Session-only storage for the 15-minute bearer token; signing out clears it.
- Administrator-only hotel, rating, and user-profile create, edit, and delete screens.
- Responsive layouts, loading and error states, and basic form validation.

Public registration creates a `USER` account. To create the administrator, set `AUTH_ADMIN_EMAIL` and `AUTH_ADMIN_PASSWORD` in the AuthService environment before starting it; the password must be 12-72 UTF-8 bytes. The AuthService database must exist. On Windows, for example:

```powershell
$env:AUTH_ADMIN_EMAIL = "admin@example.com"
$env:AUTH_ADMIN_PASSWORD = "<your-unique-password-of-at-least-12-characters>"
mvn -pl AuthService spring-boot:run
```

Set the same `JWT_SECRET` (at least 32 bytes) in AuthService, ApiGateway, HotelService, RatingService, and UserService. Then use **Admin sign in** in the frontend with the configured credentials. Bootstrap only creates an `ADMIN` when the configured email is unused; it does not promote an existing `USER`. Never commit real passwords or JWT secrets. The frontend only hides/shows controls for usability—the backend enforces access.

An administrator must add room types and set their room count, guest capacity, and nightly price before a hotel can accept reservations. Opening a hotel now automatically checks availability for tomorrow through the following day; guests can change the dates and guest count. Hotels without room types show an empty-inventory message. Pending reservations hold aggregate inventory; confirming assigns numbered rooms. Admins can check guests in during their reserved stay and check them out on or after the booked departure date. The Occupancy tab shows today's arrivals and departures and each physical room's available/occupied state. Occupancy changes are manual and are not connected to door locks or external property-management systems; payment processing is not included.
