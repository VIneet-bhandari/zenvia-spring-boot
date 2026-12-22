# Confirmation email delivery

Restart the application with your existing settings. Flyway V9 adds email_notifications. Only new verified booking confirmations create email jobs. Older bookings remain visible without triggering retroactive mail.

The worker renders the [confirmation template](../src/main/resources/templates/email/confirmation.html) with the shop, vehicle, dates, daily price and total. For account verification codes, see [identity setup](setup.md#optional-email-verification).

## Configure delivery

With mail disabled, new confirmations remain PENDING. Enabling mail automatically processes the waiting queue, including earlier test reservations created since V9. For development, use an SMTP sandbox or customer addresses you control. Check the queue before enabling actual delivery.

```sql
SELECT b.booking_reference, b.status AS booking_status, n.status AS email_status,
       n.attempt_count, n.next_attempt_at, n.sent_at, n.last_error
FROM zenvia.bookings b LEFT JOIN zenvia.email_notifications n ON n.booking_id = b.id
ORDER BY b.id DESC;
```

Keep the same PowerShell session as your database, Razorpay and Google settings. Use an SMTP provider supporting authenticated STARTTLS. MAIL_USERNAME is also the sender address. Include google only if configured.

```powershell
$env:MAIL_HOST = Read-Host 'SMTP hostname'
$env:MAIL_PORT = '587'
$env:MAIL_USERNAME = Read-Host 'Sender email address'
$env:MAIL_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'SMTP password' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'dev,google,mail'
mvn spring-boot:run
```

Make a new sandbox booking and complete payment. Check the customer inbox and the admin overview. The dev profile still defers mandatory account email verification.

## Delivery behaviour

Payment confirmation and its unique queue entry commit together. The worker checks for due jobs every ten seconds. It sends email outside the payment transaction and retries after 1, 2, 4 and 8 minutes before marking the fifth failed attempt FAILED. An interrupted worker releases its claim after five minutes. SENT means the SMTP server accepted the message. A crash between acceptance and saving SENT can cause a duplicate delivery.

The automated tests use a loopback SMTP server that captures messages in memory. No external credentials or emails are needed.

If a message is missing, compare the booking and notification statuses using the query above. A missing job on an unpaid hold is expected. For repeated failures, check `last_error`, SMTP settings and the sender account. A `SENT` message may still land in spam.
