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
- Optional booking confirmation, cancellation, and check-in emails when HotelService SMTP notifications are enabled.
- Optional Razorpay Checkout payments for bookings, confirmed by signed webhooks and refunded on cancellation.
- Individual numbered-room assignments, administrator check-in/check-out actions, and a live occupancy dashboard.
- Housekeeping and maintenance controls; rooms in cleaning or maintenance are removed from available booking inventory.
- Signed-in guest ratings; administrators retain edit/delete controls.
- Guest ratings show the reviewer's display name from the public, name-only profile endpoint.
- Account registration and sign-in through `/auth/register` and `/auth/login`.
- Forgot-password requests and one-time password-reset links; AuthService must have SMTP configured and `PASSWORD_RESET_MAIL_ENABLED=true`.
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

To enable password recovery, configure AuthService with `PASSWORD_RESET_MAIL_ENABLED=true`, SMTP settings (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`, and `MAIL_FROM`), and the public frontend origin in `FRONTEND_URL`. Links expire after 30 minutes by default and can be requested once per account per minute. Recovery returns a generic response whether or not an account exists.

HotelService can use the same SMTP variables to email guests when their booking is confirmed, cancelled, or checked in. Set `BOOKING_EMAIL_NOTIFICATIONS_ENABLED=true` in the HotelService environment to enable these optional notifications; delivery is disabled by default and happens after the booking change commits.

To enable payments, set `RAZORPAY_ENABLED=true`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, and `RAZORPAY_WEBHOOK_SECRET` in the HotelService environment using Razorpay test credentials. Configure a Razorpay webhook at `https://<public-gateway-host>/hotels/payments/razorpay/webhook` for `payment.captured`, `refund.processed`, and `refund.failed`. For local development, expose the Gateway on port 8084 through a secure tunnel and use that public HTTPS URL as the webhook endpoint; Razorpay cannot send events directly to `localhost`. Keep the key secret and webhook secret private; the key ID is sent to the browser to initialize Razorpay Checkout. Prices are charged in INR from the server-side booking snapshot. Payments are disabled by default, and a booking is confirmed only after a valid signed webhook.

With Razorpay enabled, unpaid pending bookings expire 15 minutes after creation by default. Configure `BOOKING_PENDING_EXPIRY_SECONDS` to change the payment window; `BOOKING_PENDING_EXPIRY_SCAN_INTERVAL_MS` controls the background scan interval (default 60000 ms). Expiry cancels the reservation and releases its inventory. If a payment is captured after expiry, the app requests an automatic refund.

An administrator must add room types and set their room count, guest capacity, and nightly price before a hotel can accept reservations. Opening a hotel now automatically checks availability for tomorrow through the following day; guests can change the dates and guest count. Hotels without room types show an empty-inventory message. Pending reservations hold aggregate inventory; confirming assigns numbered rooms. Admins can check guests in during their reserved stay and check them out on or after the booked departure date. Checkout changes rooms to **CLEANING**; staff mark them **AVAILABLE** after housekeeping or move them to **MAINTENANCE**. After repairs, rooms return to cleaning before being made available. The Occupancy tab shows today's arrivals and departures and room status; non-available rooms cannot be assigned or booked. These are manual operations, not connected to door locks or external property-management systems.
