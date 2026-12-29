<h1 align="center">TripEase</h1>

<p align="center"><strong>A booking lifecycle demo built with Java and Spring Boot</strong></p>

<p align="center">
  <a href="https://tripease-g3rl.onrender.com/#overview"><strong>Live demo</strong></a>
  · <a href="https://tripease-g3rl.onrender.com/swagger-ui/index.html">Swagger UI</a>
  · <a href="https://tripease-g3rl.onrender.com/v3/api-docs">OpenAPI JSON</a>
</p>

<p align="center">Java 17 · Spring Boot · Spring Data JPA · MySQL · Spring Security · Vanilla JavaScript · Docker · Render</p>

---

## Overview

TripEase models one complete cab booking workflow. A rider enters pickup, destination, and distance. The service assigns an available cab, calculates the fare, and records the trip. Completing or cancelling the trip releases the cab, and both the rider and driver can look up the trip in their history.

I built this project to practice taking a backend workflow from database modelling and REST APIs through validation, access control, frontend integration, and cloud deployment. The demo uses randomly selected available cabs and a distance supplied by the caller.

> Use fictitious names and email addresses on the public demo. Accounts and booking ownership are simplified for demonstration. Some actions in the UI require separately configured admin credentials.

## Demo walkthrough

| Step | What to show | What it demonstrates |
| --- | --- | --- |
| 1. Onboard | Add a customer, create a driver as admin, and register a cab for that driver. | Entity relationships and generated IDs. |
| 2. Book | Enter the customer ID and a route. Open the ride receipt and note the booking ID, fare, and assigned cab. | Validated request DTOs, fare calculation, and changes to cab availability. |
| 3. Close the trip | Cancel the ride, or complete it as admin. Check that the cab reappears under Available Cabs. | State transitions and release of a shared resource. |
| 4. Review history | Look up the booking by ID and open customer and driver history. | Querying related records and paging results from the database. |

## How it works

```mermaid
flowchart LR
    UI["Browser dashboard"] --> API["Spring MVC REST controllers"]
    API --> S["Services · validation boundaries and trip workflow"]
    S --> R["Spring Data JPA repositories"]
    R --> DB[("MySQL-compatible database")]
    S -. "After booking commits" .-> MAIL["Optional background confirmation"]
```

| Area | Implementation |
| --- | --- |
| Booking state | A new booking starts in `IN_PROGRESS`. It can move to `COMPLETED` or `CANCELLED`. Repeating a terminal transition returns `409 Conflict`. |
| Cab availability | Creating a booking marks its cab unavailable. Completing or cancelling changes the trip status and restores cab availability in the same transaction. |
| Fare | Distance supplied by the caller × the assigned cab’s per-kilometre rate. Completion recalculates the amount. |
| API design | Request DTOs use Bean Validation. A controller advice provides JSON errors. Customer and driver histories are paginated in the database and sorted newest first. |
| Security | Stateless HTTP Basic authentication with a BCrypt encoded, in-memory admin. Driver creation, customer deletion, booking completion, and manual cab availability changes require admin credentials. |
| Email | Optional and best effort. With credentials configured, confirmation is queued after the booking commits and sent in the background. Delivery failures cannot roll back the booking. |
| UI and deployment | Spring Boot serves the responsive HTML, CSS, and JavaScript alongside the API. A multi-stage Docker build packages the app for Render. |

## API at a glance

| Area | Method and route | Demo access |
| --- | --- | --- |
| Booking | `POST /booking/book/customer/{customerId}` | Public |
| Booking lookup | `GET /booking/{bookingId}` | Public |
| Ride history | `GET /booking/customer/{customerId}?page=0&size=10` | Public |
| Trip history | `GET /booking/driver/{driverId}?page=0&size=10` | Public |
| Complete | `PUT /booking/{bookingId}/complete` | Admin |
| Cancel | `PUT /booking/{bookingId}/cancel` | Public |
| Fleet | `GET /cab/available` | Public |
| Register a cab | `POST /cab/register-cab/driver/{driverId}` | Public |
| Set cab availability | `PATCH /cab/{cabId}/availability?available=false` | Admin |
| Customer | `POST /customer/add-customer`, `GET /customer/{customerId}`, `PUT /customer/{customerId}` | Public |
| Delete a customer | `DELETE /customer/{customerId}` | Admin |
| Driver lookup | `GET /driver/{driverId}` | Public |
| Add a driver | `POST /driver/add-driver` | Admin |

For example, a booking request body looks like this.

```json
{
  "pickup": "Central Station",
  "destination": "Airport Terminal 2",
  "tripDistanceInKm": 12.5
}
```

History responses contain a `content` array and a `page` object with `number`, `size`, `totalPages`, and `totalElements`. Page numbers start at zero, and the maximum page size is 100.

## Run locally

**Prerequisites:** Java 17, Git, and a running MySQL instance. The repo includes a Maven wrapper.

```powershell
git clone https://github.com/swapnilsharma102004/TripEase.git
cd TripEase

$env:SPRING_DATASOURCE_URL = "jdbc:mysql://localhost:3306/tripease-db?createDatabaseIfNotExist=true"
$env:SPRING_DATASOURCE_USERNAME = "root"
$env:SPRING_DATASOURCE_PASSWORD = "<your-local-mysql-password>"
$env:TRIPEASE_ADMIN_USERNAME = "local-admin"
$env:TRIPEASE_ADMIN_PASSWORD = "<choose-a-local-admin-password>"
$env:TRIPEASE_BOOKING_EMAIL_ENABLED = "false"

.\mvnw.cmd spring-boot:run
```

On macOS or Linux, use `export NAME=value` to set the same variables, then run `sh ./mvnw spring-boot:run`. The database account needs permission to create the schema or access an existing one.

Open [TripEase](http://localhost:8080/) or [Swagger UI](http://localhost:8080/swagger-ui.html).

### Run the integration suite

```powershell
.\mvnw.cmd test
```

The [MockMvc integration suite](src/test/java/com/example/TripEase/TripEaseApiTests.java) uses in-memory H2 in MySQL compatibility mode and a test mail sender. It covers booking transitions, cab availability, both histories, profile management, validation, and public versus admin access.

## Deployment configuration

Render builds the repository-root [Dockerfile](Dockerfile). Configure the following on the web service, using a reachable MySQL or MySQL-compatible database. Keep passwords in the service’s environment settings.

| Variable | Purpose |
| --- | --- |
| `PORT` | HTTP port. Use `10000` on Render; local default is `8080`. |
| `SPRING_DATASOURCE_URL` | JDBC URL in the form `jdbc:mysql://HOST:PORT/DATABASE`. Add the TLS settings specified by your provider. |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | Database credentials. |
| `TRIPEASE_ADMIN_USERNAME` / `TRIPEASE_ADMIN_PASSWORD` | Admin credentials. Always override the local defaults in a public deployment. |
| `TRIPEASE_BOOKING_EMAIL_ENABLED` | Set to `false` for a demo without SMTP. |
| `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | Optional SMTP credentials when confirmation delivery is enabled. |

## How I present this in interviews

> I built and deployed a booking lifecycle demo in Spring Boot. I modelled the relationships between customers, drivers, cabs, and bookings, then built a dashboard over the REST API. The part I’d walk through is what happens when a ride ends: its status and the cab’s availability change together. I tested that flow, handled invalid transitions, and moved optional email delivery out of the booking request so a mail failure can’t undo a ride.

**What I’d improve next**

- **Concurrent booking.** Add a database lock or conditional reservation so two simultaneous requests cannot claim the same cab. Verify it with a concurrent integration test against MySQL.
- **Customer and driver identity.** Add accounts and enforce booking ownership. In this demo, anyone with a booking ID can cancel that booking.
- **Real-world routing and payments.** Replace caller-entered distance and random cab assignment with route estimates and location-aware matching. Add payments as a separate workflow.
- **Reliable notifications.** Use an outbox and retries if confirmation delivery needs to survive restarts or temporary provider outages.
