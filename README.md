Microservices Demo

Authentication: run AuthService on port 8086 and set the same `JWT_SECRET` (at least 32 bytes) for AuthService and ApiGateway. Configure `AUTH_DB_URL`, `AUTH_DB_USERNAME`, and `AUTH_DB_PASSWORD` for its MySQL database. To provision an administrator on first startup, set `AUTH_ADMIN_EMAIL` and `AUTH_ADMIN_PASSWORD` (12-72 UTF-8 bytes). Public registration always creates a `USER`; never send a role in a registration request.

On Windows PowerShell, set the bootstrap values before starting AuthService:

```powershell
$env:AUTH_ADMIN_EMAIL = "admin@example.com"
$env:AUTH_ADMIN_PASSWORD = "<your-unique-password-of-at-least-12-characters>"
$env:JWT_SECRET = "<same-random-secret-of-at-least-32-bytes-used-by-all-services>"
mvn -pl AuthService spring-boot:run
```

Set the same `JWT_SECRET` in every secured service and restart them. The AuthService database must exist and be reachable. Use the configured email and password with **Admin sign in** in the frontend. The bootstrap creates an `ADMIN` only if that email is not already registered; if it is already a regular `USER`, choose a different unused admin email. Never commit real passwords or JWT secrets.

After a guest registers or signs in through the frontend, the frontend creates their User Service profile using the authenticated account ID. The profile is then visible in the administrator's Users tab and the same account ID is used for guest ratings and reservations. Existing accounts without a profile are provisioned the next time they sign in.

Use `POST /auth/register` or `POST /auth/login` through the gateway with JSON `{ "email": "name@example.com", "password": "a-long-password" }`. Include the returned token on protected routes as `Authorization: Bearer <accessToken>`. Access tokens expire after 15 minutes. Hotel and rating reads are public; all user routes and all write operations require the `ADMIN` role. `GET /auth/me` returns the authenticated account.

The User, Hotel, and Rating services keep their existing unpaged collection routes for compatibility. Paginated alternatives return `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, and `last`:

- `GET /users/paged`
- `GET /hotels/paged`
- `GET /ratings/paged`
- `GET /ratings/users/{userId}/paged`
- `GET /ratings/hotels/{hotelId}/paged`

Paging is zero-based, defaults to 20 results, and caps page size at 100. Use standard Spring paging parameters such as `?page=0&size=10&sort=name,asc`.

Rating updates verify that the referenced user and hotel exist. Signed-in rating submissions take the reviewer identity from the JWT and verify the hotel; updates remain administrator-only. If a referenced service is unavailable, the Rating Service returns `503` rather than saving a rating with unchecked references.
The remaining reference checks use `GET /users/{userId}/exists` and `GET /hotels/{hotelId}/exists` to avoid loading full profile data.

Hotel room inventory and date-based reservations are managed by HotelService:

- Administrators create room types with guest capacity, room count, and nightly price using `POST /hotels/{hotelId}/rooms`; public clients can list them with `GET /hotels/{hotelId}/rooms`.
- `GET /hotels/{hotelId}/rooms/availability?checkIn=YYYY-MM-DD&checkOut=YYYY-MM-DD&guests=2` returns available and reserved rooms for each matching room type.
- Signed-in accounts request a reservation with `POST /hotels/bookings` and `{ "roomTypeId": "...", "checkIn": "YYYY-MM-DD", "checkOut": "YYYY-MM-DD", "guests": 2, "rooms": 1 }`.
- Pending, confirmed, and checked-in reservations hold inventory. Guests can see their reservations with `GET /hotels/bookings/mine` and cancel before check-in with `DELETE /hotels/bookings/{bookingId}`. Administrators can list all bookings, confirm pending bookings, and cancel pending or confirmed bookings using `PUT /hotels/bookings/{bookingId}/status` with `{ "status": "CONFIRMED" }` or `{ "status": "CANCELLED" }`. Confirmation assigns numbered physical rooms for the reserved dates.
- Administrators use `POST /hotels/bookings/{bookingId}/check-in` during the booked stay and `POST /hotels/bookings/{bookingId}/check-out` on or after the check-out date. These transition confirmed bookings to `CHECKED_IN` and then `CHECKED_OUT`; the assigned rooms are marked occupied and released at checkout. `POST /hotels/bookings/{bookingId}/assign-rooms` assigns unassigned legacy confirmed bookings. Invalid transitions and overlapping room assignments are rejected.
- `GET /hotels/bookings/occupancy` returns today's arrivals/departures, occupied room count, and physical room inventory/status. The frontend exposes the same data in the administrator's Occupancy tab. Numbered physical rooms are generated from each room type's configured inventory.
- HotelService migrations V1-V3 create the hotel, inventory, booking, and physical-occupancy schema. V3 backfills numbered rooms for existing inventory. Existing confirmed bookings remain valid; admins can assign their physical rooms from the Bookings tab before check-in.
- Hotels without configured room types cannot accept bookings. An administrator must open the hotel details in the frontend and add at least one room type before availability can be searched.

Signed-in users can submit hotel ratings through `POST /ratings`; the service uses the JWT account ID as the reviewer identity. Rating edits and deletions remain administrator-only. Hotel/room browsing and ratings remain public.

Reservations do not include payment processing. Pending reservations hold aggregate inventory without a physical room; confirming a booking assigns physical rooms for its date range. The occupancy status reflects the check-in/check-out actions and is not connected to door locks or external property-management systems.

Flyway owns schema creation for new databases; Hibernate validates the schema at startup. Existing non-empty databases are baselined at version 1 and must already match the entity schema. Migration files are in each service's `src/main/resources/db/migration` directory.

AuthService is included in the root Maven reactor and registers with Eureka on port 8086. Create its database before starting it (`CREATE DATABASE auth_db;`). Set a strong, random `JWT_SECRET` of at least 32 bytes in the environment of AuthService, ApiGateway, UserService, HotelService, and RatingService; all five must use exactly the same value. Set `AUTH_ADMIN_EMAIL` and `AUTH_ADMIN_PASSWORD` together to create the initial administrator. Restrict `FRONTEND_ALLOWED_ORIGIN` to the actual frontend origin outside local development.

For protected API requests, send an `Authorization` header whose value is `Bearer <accessToken>`. Public registrations receive the `USER` role; the current permission policy allows users to browse hotels and ratings and reserves profile access and all data writes for `ADMIN`.
