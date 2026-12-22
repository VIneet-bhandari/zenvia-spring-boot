# Implementation guide

Follow the original build sequence or open a topic directly. Flyway applies the [versioned migrations](../src/main/resources/db/migration) on startup. A fresh checkout needs only the current setup, with no separate installation for each phase.

| Phase | What changed | Migration | Guide |
| --- | --- | --- | --- |
| 1 | Spring Boot foundation and schema history | V1 | [Local development](setup.md) · [Architecture](architecture.md) |
| 2 | Customer and owner registration | V2 | [Local accounts](setup.md#local-accounts) |
| 3 | Session login, dashboards and administrator setup | — | [Administrator setup](setup.md#optional-local-administrator) |
| 4 | Licence details, Google login and email verification | V3 | [Customer identity](setup.md#customer-identity-and-integrations) |
| 5 | Shop creation and soft deletion | V4 | [Shop management](architecture.md#shop-management) |
| 6 | Approval, rejection and resubmission | V5 | [Shop reviews](architecture.md#shop-reviews) |
| 7 | Vehicles, registration numbers and photo storage | V6 | [Vehicles and photos](architecture.md#vehicles-and-photos) |
| 8 | Calendar and price quotes | V7 | [Availability](bookings.md#availability-and-quotes) |
| 9 | Transactional holds and expiration | — | [Reservations](bookings.md#temporary-reservations) |
| 10 | Sandbox payments, callbacks and recovery | V8 | [Razorpay](payments.md) |
| 11 | Booking history, completion and confirmation emails | V9 | [History](bookings.md#history-and-completion) · [Delivery](notifications.md) |
| 12 | Responsive interface, search and galleries | — | [Interface](architecture.md#interface) · [Manual checks](testing.md#manual-checks) |
| 13 | Automated verification on H2 and MySQL | — | [GitHub Actions](testing.md#github-actions) |

[Back to Zenvia](../README.md)
