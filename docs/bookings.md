# Booking workflow

A quote does not hold dates. The customer must reserve the vehicle before checkout.

```mermaid
flowchart TD
    A[Choose a vehicle and dates] --> B{Valid and available?}
    B -->|No| A
    B -->|Yes| C[Show inclusive quote]
    C --> D[Customer requests a reservation]
    D --> E[Lock customer, shop and vehicle]
    E --> F{Profile eligible and dates still free?}
    F -->|No| G[Reject request without a hold]
    F -->|Yes| H[PENDING_PAYMENT]
    H -->|Deadline passes| I[EXPIRED]
    H -->|Listing removed| J[CANCELLED]
    H -->|Verified capture and valid hold| K[CONFIRMED]
    K -->|Return date has ended| L[COMPLETED]
```

Two inclusive ranges overlap when `startA <= endB` and `endA >= startB`. For example, a rental from the 8th through the 10th blocks another pickup on the 10th. At ₹600 per day those three days cost ₹1,800. The 11th can be booked if available.

## Availability and quotes

Restart the application with the usual database settings. Flyway V7 creates the bookings table. Open an approved shop and select a vehicle. Visitors can check dates and prices without signing in. Requesting a quote leaves the dates open.

- Select pickup and return on the calendar or enter them in the date fields. Click the same day twice for a single day. Clear dates to start over.
- The server uses Asia/Kolkata time. Both dates must fall between today and the last day of next month, inclusive. A rental can span at most 14 days.
- Confirmed bookings and unexpired payment holds block every day in their ranges. A new bookings table will have no blocked dates.
- The price is calculated from the stored daily rate using BigDecimal. The browser formats the server response in INR.

The vehicle page calls GET /vehicles/{id}/availability for the calendar and GET /vehicles/{id}/quote?start=YYYY-MM-DD&end=YYYY-MM-DD for a quote. Invalid dates return 400, unavailable listings return 404 and overlapping dates return 409. Availability can change after a quote.

## Temporary reservations

Reservations use the V7 bookings table. Sign in as a customer and complete your phone and licence details. The licence must cover the last selected day. The dev profile defers email verification unless REQUIRE_VERIFIED_EMAIL is true. Other profiles require verified email by default.

1. Open a vehicle from an approved shop, choose dates, check the price and select **Reserve for 10 minutes**. The server checks the dates and calculates the total again inside a transaction.
2. Open **My reservations** to revisit the countdown. Refreshing never extends a hold. Only the customer who created a reservation can open its details.
3. Overlapping dates are unavailable until the hold expires. A hold stops blocking dates at its deadline even if the cleanup task has not run yet. The task updates expired rows every 30 seconds.
4. Removing a shop or vehicle cancels its active unpaid holds. Confirmed bookings remain stored. A registration number with a confirmed rental ending today or later cannot be relisted. See [payment verification](payments.md).

ReservationService locks the customer, then the shop for shared access, then the vehicle for exclusive access. The overlap query runs at READ COMMITTED after acquiring the vehicle lock. MySQL sessions use UTC for timestamps and a five-second InnoDB lock wait limit. Calendar dates follow Asia/Kolkata. A conflict returns HTTP 409. A lock timeout returns HTTP 503 so the customer can retry.

Use `mvn -Dtest=ReservationTests test` for the reservation suite. The default test profile uses H2. These tests insert fixtures, so any MySQL override must use a separate empty test database.

```sql
SELECT booking_reference, vehicle_id, start_date, end_date, total_days, total_amount,
       status, expires_at, TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP, expires_at) AS seconds_left
FROM zenvia.bookings ORDER BY id DESC;
```

## History and completion

| Dashboard | What you can check |
| --- | --- |
| Customer → My reservations | All reservations, payment due, upcoming and active rides, and completed rides |
| Shop owner → Shop bookings | Bookings for your own shops, including historical listings |
| Administrator → All bookings | Platform-wide history and confirmation delivery status |

The completion task runs on startup and every minute. A confirmed rental stays active throughout its inclusive return date and becomes COMPLETED after that day ends in Asia/Kolkata.

See [confirmation delivery](notifications.md) for queue status and diagnostics.
