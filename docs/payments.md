# Razorpay test payments

The server uses the saved booking total in paise. The browser cannot supply a different price. External gateway requests run outside the database transactions.

```mermaid
flowchart TD
    A[Customer selects Pay] --> B[Validate hold and create or recover order]
    B --> C[Razorpay test checkout]
    C --> D[Verify callback signature against stored order]
    W[Webhook] --> X[Verify signature over raw body]
    D -->|Valid| E[Fetch payment from Razorpay]
    X -->|Valid| E
    R[Manual status refresh] --> E
    E --> O{Matches stored order?}
    O -->|No| N[Stop without confirming]
    O -->|Yes| F{Payment status}
    F -->|Authorized| G[PENDING]
    F -->|Failed| H[FAILED]
    F -->|Captured| I{Amount, currency and hold valid?}
    I -->|Yes| J[Save SUCCESS, confirm booking and queue email]
    I -->|Capture cannot be applied| K[REFUND_PENDING]
    K --> L[Admin reviews and issues refund in Razorpay if needed]
    L -->|Full refund verified| M[REFUNDED]
```

An invalid signature stops processing. Repeated reports of an already successful payment do not confirm the reservation twice. A separate duplicate capture needs review.

## Test checkout

Flyway V8 adds gateway order tracking to bookings and a payments table for individual attempts. Local login, browsing and reservations still work without gateway settings. Only keys starting with `rzp_test_` are accepted.

1. Generate [Razorpay Test Mode API keys](https://razorpay.com/docs/payments/dashboard/account-settings/api-keys/). Enable automatic capture for simulated payments. Keep secrets out of source control and chat.
2. Keep the same database, profile, Google and licence settings used for reservations. In that PowerShell session enter the following before restarting.

```powershell
$env:RAZORPAY_KEY_ID = Read-Host 'Razorpay test key ID'
$env:RAZORPAY_KEY_SECRET = [System.Net.NetworkCredential]::new('', (Read-Host 'Razorpay test key secret' -AsSecureString)).Password
mvn spring-boot:run
```

3. Sign in as a customer with a completed profile. Make a new reservation, select **Pay** and use the [Razorpay test checkout instructions](https://razorpay.com/docs/payments/payment-gateway/web-integration/standard/integration-steps/). The minimum order is INR 1. Only a verified captured payment for the correct order, currency and amount can confirm a valid hold.
4. If a callback is lost, reopen **My reservations** and use **Check payment status** before retrying. If a gateway order request times out, wait 30 seconds and retry on the same reservation. The server checks the receipt before creating another order. A retry never extends the hold.

### Signed webhooks

For automatic recovery when a browser closes, configure Razorpay Test Mode to POST to a publicly reachable HTTPS endpoint ending in `/webhooks/razorpay`. A localhost address cannot receive external webhooks. Use a separate random webhook secret and register payment.captured, payment.authorized, payment.failed and order.paid. In the same shell set the following variable before launching Maven.

```powershell
$env:RAZORPAY_WEBHOOK_SECRET = [System.Net.NetworkCredential]::new('', (Read-Host 'Webhook secret' -AsSecureString)).Password
```

The app checks the [signature over the original webhook bytes](https://razorpay.com/docs/webhooks/validate-test/) and looks up payment details with the configured gateway account. Without this secret the webhook endpoint returns 503. Local checkout and manual status refresh still work. No public tunnel is started automatically.

### Review exceptions

Under **Administrator dashboard → Review payment exceptions**, inspect captured payments that cannot be applied, including late or duplicate charges. REFUND_PENDING is a review flag. No refund is sent automatically. Use the Razorpay test dashboard for any required full refund, then refresh the status in Zenvia. See [confirmation email delivery](notifications.md).

```sql
SELECT b.booking_reference, b.status AS booking_status, p.gateway_payment_id,
       p.amount, p.currency, p.status AS payment_status, p.reason
FROM zenvia.bookings b LEFT JOIN zenvia.payments p ON p.booking_id = b.id
ORDER BY b.id DESC, p.id DESC;
```

The automated PaymentTests use a loopback HTTP simulator with synthetic credentials. They never contact Razorpay.
