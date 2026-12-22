# Zenvia

A bike and scooty rental application built with Java 21 and Spring Boot. Riders can compare local shops, reserve a vehicle and complete a **Razorpay test payment**. Prices are in INR and rental days follow India time.

[Quick start](#local-setup) · [Screenshots](#screenshots) · [Booking workflow](docs/bookings.md) · [Payment workflow](docs/payments.md) · [Documentation](#documentation)

## The problem

Two riders can see the same dates as available before either pays. Zenvia checks availability again under a database lock, holds the dates for ten minutes and confirms the booking only after verifying payment. Unpaid holds expire automatically.

## Features

| Role | Capabilities |
| --- | --- |
| Customer | Search approved shops by name, city or PIN code. Filter bikes and scooties, view photos and get an inclusive quote for up to 14 days. Register locally or sign in with Google, complete a driver profile, reserve, pay and review bookings. |
| Shop owner | Manage one active shop, upload photos, resubmit a rejected shop, add or remove vehicles and view shop bookings. Removing a listing preserves booking history. |
| Administrator | Approve or reject shops, view bookings and email delivery status, and review payments that may need a manual refund. |

## Screenshots

Desktop search and mobile vehicle details, captured locally with sample listings.

![Zenvia homepage with location search and approved rental shops](docs/images/home-desktop.png)

<details>
<summary>Mobile views</summary>

<img src="docs/images/home-mobile.png" alt="Mobile shop search" width="280">
<img src="docs/images/vehicle-mobile.png" alt="Vehicle gallery, daily rate and specifications" width="280">

</details>

## Technology stack

| Area | Tools |
| --- | --- |
| Web | Spring Boot, Spring MVC, Thymeleaf, Bootstrap grid, CSS, JavaScript |
| Identity | Spring Security, BCrypt, Google OpenID Connect, Bean Validation |
| Data | Spring Data JPA, Hibernate, MySQL 8, Flyway |
| Integrations | Razorpay Test Mode, Spring Mail |
| Build and tests | Java 21, Maven, JUnit, MockMvc, H2, MySQL, GitHub Actions |

## Architecture

```mermaid
flowchart LR
    B[Browser] --> S[Spring Security]
    S --> C[MVC controllers]
    C --> T[Thymeleaf views]
    T --> B
    C --> L[Application services]
    L --> R[JPA repositories]
    R --> D[(MySQL)]
    L --> I[Local image files]
    S --> G[Google sign-in]
    L --> P[Razorpay test API]
    W[Scheduled workers] --> L
    W --> M[SMTP]
```

Controllers accept form data and return HTML or JSON. Services enforce eligibility, pricing and booking rules. Scheduled tasks expire holds, complete rentals and deliver queued email.

## Database

```mermaid
erDiagram
    users ||--o| customer_profiles : has
    users ||--o{ shops : owns
    users |o--o{ shops : reviews
    shops ||--o{ shop_images : displays
    shops ||--o{ vehicles : lists
    vehicles ||--o{ vehicle_images : displays
    users ||--o{ bookings : makes
    vehicles ||--o{ bookings : receives
    bookings ||--o{ payments : tracks
    bookings ||--o| email_notifications : queues
```

An owner may have several historical shops. Only one can be active. A booking stores its quoted rate and total, and can have several payment attempts with at most one success.

## Local setup

Install JDK 21, Maven 3.9+ and MySQL 8. In MySQL, run `CREATE DATABASE zenvia CHARACTER SET utf8mb4;` and give a dedicated local account permission to manage that schema.

From the directory containing `pom.xml`, run these commands in PowerShell for a basic local instance.

```powershell
mvn -v
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
mvn spring-boot:run
```

Open [localhost:8080](http://localhost:8080). Flyway creates the tables. If the [Windows startup hook](docs/setup.md#optional-windows-setup-for-repeated-local-runs) is already configured, run just `mvn spring-boot:run`.

For a complete checkout, configure the [licence key](docs/setup.md#customer-profile) and [Razorpay test keys](docs/payments.md). Google sign-in and [SMTP delivery](docs/notifications.md) are optional in development.

## Environment variables

| Name | Purpose |
| --- | --- |
| `JAVA_HOME` | JDK used by Maven |
| `SPRING_PROFILES_ACTIVE` | Active Spring configurations |
| `PORT` | HTTP server port |
| `DB_URL` | MySQL JDBC connection URL |
| `DB_USERNAME` | Database account |
| `DB_PASSWORD` | Database password |
| `ZENVIA_IMAGE_DIR` | Uploaded photo directory |
| `LICENCE_ENCRYPTION_KEY` | Protection of stored licence numbers |
| `REQUIRE_VERIFIED_EMAIL` | Email verification requirement for reservations in development |
| `GOOGLE_CLIENT_ID` | Google OAuth client identifier |
| `GOOGLE_CLIENT_SECRET` | Google OAuth client secret |
| `RAZORPAY_KEY_ID` | Razorpay test key identifier |
| `RAZORPAY_KEY_SECRET` | Gateway authentication and checkout signature verification |
| `RAZORPAY_WEBHOOK_SECRET` | Incoming webhook signature verification |
| `MAIL_HOST` | SMTP server |
| `MAIL_PORT` | SMTP port |
| `MAIL_USERNAME` | SMTP account and sender address |
| `MAIL_PASSWORD` | SMTP credential |
| `ADMIN_EMAIL` | Initial administrator email |
| `ADMIN_PASSWORD` | Initial administrator password |

## Demo credentials

There are no shared demo passwords. Create separate accounts at [customer registration](http://localhost:8080/register/customer) and [owner registration](http://localhost:8080/register/owner). Use fictional licence details and an inbox you control. Follow the [one-time administrator setup](docs/setup.md#optional-local-administrator) to approve a sample shop.

## Testing

Run `mvn clean verify` with Java 21 and no datasource overrides. The default suite uses H2. [GitHub Actions](.github/workflows/verify.yml) repeats reservation and payment tests on a disposable MySQL instance. The tests use simulated payment and mail services.

## Future improvements

- Support vehicle edits while preserving historical booking prices.
- Add cancellation policies and a customer refund request flow.
- Move photo storage to an object store for deployments with multiple servers.

## Documentation

- [Local accounts, integrations and Windows setup](docs/setup.md)
- [Architecture, shop approvals and photo storage](docs/architecture.md)
- [Booking workflow and concurrency](docs/bookings.md)
- [Razorpay workflow, webhooks and refunds](docs/payments.md)
- [Confirmation emails and retries](docs/notifications.md)
- [Automated tests and manual checks](docs/testing.md)
- [Phase-by-phase implementation guide](docs/implementation-guide.md)
