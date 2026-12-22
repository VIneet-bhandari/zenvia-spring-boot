# Zenvia

## Phase 13 automated checks

The workflow in `.github/workflows/verify.yml` runs on pushes, pull requests and manual dispatch. After publishing it, open the repository's Actions tab and select **Verify Zenvia** to inspect a run.

1. Java 21 and Maven run `mvn verify` against H2. This includes checks for the public assets, guest and customer navigation, access to staff pages, and the existing application tests.
2. The job repeats the reservation and payment tests against a fresh MySQL 8.0 service. Flyway applies the migrations before the tests. The second run checks booking concurrency and payment processing on the same database engine used by the application.

The workflow uses disposable database credentials, a simulated payment gateway and test mail delivery. It needs no personal settings or GitHub secrets. For local verification, use `mvn verify` without datasource overrides. Never point these tests at the development or production database because they write test records.

## Optional Windows setup for repeated local runs

If your Maven hook is already installed, run `mvn spring-boot:run` from the directory containing pom.xml. For a fresh Windows setup with Maven supporting mavenrc_pre.cmd, use the following steps.

1. Copy `scripts/windows/zenvia-settings.ps1` into `%LOCALAPPDATA%\Zenvia`. Keep this directory outside the project.
2. Copy `scripts/windows/mavenrc_pre.cmd.example` to `%USERPROFILE%\mavenrc_pre.cmd` and replace both directory placeholders with absolute paths without trailing slashes. Preserve any existing hook by merging the example into it.
3. Run `mvn spring-boot:run` from the project directory in PowerShell. Enter the MySQL, Google OAuth, Razorpay test and Gmail credentials at the prompts. The hook activates dev, google and mail. Mail delivery may process queued confirmations.

Windows PowerShell encrypts settings.dpapi for your local account. Programs running as you can decrypt it. Only use this hook with trusted project code. Keep the separate licence key described below for customer profile updates.

To replace the saved settings, run this in PowerShell.

```powershell
powershell.exe -NoProfile -File "$env:LOCALAPPDATA\Zenvia\zenvia-settings.ps1" -Mode Reset
```

## Phase 12 responsive interface

Restart the application with your existing development settings and refresh the browser. This phase requires no database migration or SMTP setup.

The shared header and footer live in `templates/fragments/layout.html`. The interface uses a locally hosted Bootstrap grid, Manrope font and custom CSS. See `static/css` for the asset licenses. The homepage uses an AI-generated motorcycle image. Shop and vehicle galleries use the uploaded photos.

### Manual checks

1. Search approved shops by city, PIN code or name. Try an unmatched search, clear it and change the sort order. Search and sorting run in the browser over the loaded shops.
2. Open a shop, filter by vehicle type and switch photos on a vehicle with multiple images.
3. Check calendar availability and the price for selected dates. Use Razorpay test mode for any checkout.
4. On a phone, open the navigation menu and check each role's dashboard using its own account.

## Phase 11 confirmation mail and booking history

Restart the application with your existing settings. Flyway V9 adds email_notifications. Only new verified booking confirmations create email jobs. Older bookings remain visible without triggering retroactive mail.

| Dashboard | What you can check |
| --- | --- |
| Customer → My reservations | All reservations, payment due, upcoming and active rides, and completed rides |
| Shop owner → Shop bookings | Bookings for your own shops, including historical listings |
| Administrator → All bookings | Platform-wide history and confirmation delivery status |

The completion task runs on startup and every minute. A confirmed rental stays active throughout its inclusive return date and becomes COMPLETED after that day ends in Asia/Kolkata.

### Configure delivery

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

### Delivery behaviour

Payment confirmation and its unique queue entry commit together. The worker checks for due jobs every ten seconds. It sends email outside the payment transaction and retries after 1, 2, 4 and 8 minutes before marking the fifth failed attempt FAILED. An interrupted worker releases its claim after five minutes. SENT means the SMTP server accepted the message. A crash between acceptance and saving SENT can cause a duplicate delivery.

The automated tests use a loopback SMTP server that captures messages in memory. No external credentials or emails are needed.

## Phase 10 Razorpay Test Mode

Flyway V8 adds gateway order tracking to bookings and a payments table for individual attempts. Local login, browsing and reservations still work without gateway settings. Only keys starting with `rzp_test_` are accepted.

1. Generate [Razorpay Test Mode API keys](https://razorpay.com/docs/payments/dashboard/account-settings/api-keys/). Enable automatic capture for simulated payments. Keep secrets out of source control and chat.
2. Keep the same database, profile, Google and licence settings you used in Phase 9. In that PowerShell session enter the following before restarting.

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

Under **Administrator dashboard → Review payment exceptions**, inspect captured payments that cannot be applied, including late or duplicate charges. REFUND_PENDING is a review flag. No refund is sent automatically. Use the Razorpay test dashboard for any required full refund, then refresh the status in Zenvia. Confirmation email delivery belongs to Phase 11.

```sql
SELECT b.booking_reference, b.status AS booking_status, p.gateway_payment_id,
       p.amount, p.currency, p.status AS payment_status, p.reason
FROM zenvia.bookings b LEFT JOIN zenvia.payments p ON p.booking_id = b.id
ORDER BY b.id DESC, p.id DESC;
```

The automated PaymentTests use a loopback HTTP simulator with synthetic credentials. They never contact Razorpay.

## Phase 9 temporary reservations

Restart using the existing database settings. Phase 9 uses the V7 table without another migration. Sign in as a customer and complete your phone and licence details. The licence must cover the last selected day. The dev profile defers email verification unless REQUIRE_VERIFIED_EMAIL is true. Other profiles require verified email by default.

1. Open an approved vehicle, choose dates, check the price and select **Reserve for 10 minutes**. The server checks the dates and calculates the total again inside a transaction.
2. Open **My reservations** to revisit the countdown. Refreshing never extends a hold. Only the customer who created a reservation can open its details.
3. Overlapping dates are unavailable until the hold expires. A hold stops blocking dates at its deadline even if the cleanup task has not run yet. The task updates expired rows every 30 seconds.
4. Removing a shop or vehicle cancels its active unpaid holds. Confirmed bookings remain stored. A registration number with a confirmed rental ending today or later cannot be relisted. Payment and confirmation are reserved for Phase 10.

ReservationService locks the customer, then the shop for shared access, then the vehicle for exclusive access. The overlap query runs at READ COMMITTED after acquiring the vehicle lock. MySQL sessions use UTC for timestamps and a five-second InnoDB lock wait limit. Calendar dates follow Asia/Kolkata. A conflict returns HTTP 409. A lock timeout returns HTTP 503 so the customer can retry.

Use `mvn -Dtest=ReservationTests test` for the reservation suite. The default test profile uses H2. These tests insert fixtures, so any MySQL override must use a separate empty test database.

```sql
SELECT booking_reference, vehicle_id, start_date, end_date, total_days, total_amount,
       status, expires_at, TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP, expires_at) AS seconds_left
FROM zenvia.bookings ORDER BY id DESC;
```

## Phase 8 availability and quotes

Restart the application with the usual database settings. Flyway V7 creates the bookings table. Open an approved shop and select a vehicle. Visitors can check dates and prices without signing in. No booking is saved and no dates are reserved by this phase.

- Select pickup and return on the calendar or enter them in the date fields. Click the same day twice for a single day. Clear dates to start over.
- The server uses Asia/Kolkata time. Both dates must fall between today and the last day of next month, inclusive. A rental can span at most 14 days.
- Confirmed bookings and unexpired payment holds block every day in their ranges. A new bookings table will have no blocked dates. Automated tests insert sample ranges only in H2.
- The price is calculated from the stored daily rate using BigDecimal. The browser formats the server response in INR.

The vehicle page calls GET /vehicles/{id}/availability for the calendar and GET /vehicles/{id}/quote?start=YYYY-MM-DD&end=YYYY-MM-DD for a quote. Invalid dates return 400, unavailable listings return 404 and overlapping dates return 409. Availability can change after a quote.

## Phase 7 vehicles and photos

Restart the app with your usual database and login settings. Flyway V6 creates vehicles, shop_images and vehicle_images. No cloud credentials are required.

1. Sign in as a shop owner and choose **Manage my shop**. Existing shops can add photos directly. New shops need at least one photo.
2. Select **Manage vehicles** to add a bike or scooty. Use a positive engine capacity in cc and a positive daily price in INR with up to two decimal places. The registration number is stored in uppercase without spaces or hyphens and must be unique across active vehicles.
3. Choose one to five JPEG or PNG files per listing, each at most 5 MB and 16 megapixels. The first photo is the cover. Check the details before saving because vehicle editing is disabled.
4. Open the homepage as a visitor. Select an approved shop and click a vehicle name to see its details. Pending and rejected shops are private.
5. On a sample listing, choose **Remove vehicle** and confirm. Removing an entire shop also retires its vehicles. Old records and files remain stored. Public detail pages and image URLs stop working for removed listings.

ImageStorage checks the decoded format and dimensions and writes re-encoded images to the server's local disk. The default directory is .zenvia/images under the Java user home. Set ZENVIA_IMAGE_DIR to a persistent absolute directory before starting the server to override it. Back up the directory with MySQL and move the files if changing directories. MySQL holds ordered /media/ URLs. Test uploads go to target/test-uploads.

```sql
SELECT id, shop_id, name, vehicle_type, daily_price, deleted_at FROM zenvia.vehicles;
SELECT vehicle_id, display_order, image_url FROM zenvia.vehicle_images ORDER BY vehicle_id, display_order;
```

## Phase 6 shop reviews

Restart with the existing database settings to apply V5. If needed, follow [Optional local administrator](#optional-local-administrator) below once. Restore your usual profiles after provisioning, including google if used.

1. As an administrator, open /admin/shops and choose a pending shop. The Approved and Rejected tabs show prior decisions for active shops.
2. Reject the sample shop with a reason. The owner can read the reason, correct the details and resubmit at /owner/shop. Resubmission clears the previous decision and increments the revision.
3. Reopen the updated submission as admin and select **Approve and publish**. The homepage and /shops/{id} now show the approved shop to visitors. A deleted or unapproved shop returns 404 at that address.

Review and deletion lock the same shop row. Each review form carries the revision that was displayed. Stale decisions cannot approve a changed submission. Only the latest decision is stored.

## Phase 5 shop management

Restart the application using your existing database settings. Flyway V4 adds the shops table. Sign in as a shop owner and choose **Manage my shop** or open /owner/shop. Enter a six-digit Indian PIN code and a contact number of 10–15 digits with an optional leading +.

Each new shop starts in PENDING_APPROVAL. The server takes ownership from the signed-in account. ShopService locks that account while creating or deleting a shop. A unique generated column also prevents two active shops for the same owner.

To test deletion, use a sample shop. Expand **Delete shop** and confirm. The row keeps its history with a deleted_at timestamp. A replacement gets a new ID and starts pending approval. Images come in Phase 7. Email verification remains deferred.

```sql
SELECT id, owner_id, name, approval_status, deleted_at FROM zenvia.shops ORDER BY id;
```

## Phase 4 setup

Keep your existing dev database settings. Restarting applies migration V3 and preserves existing accounts. No manual SQL is required. Local sign-in works independently of the following settings. Use fictional licence details during development.

### Customer profile

Generate a random 32-byte key once in PowerShell. This saves a Windows-protected copy outside the project for this Windows account. Choose a secure backup plan before storing real data. Losing the key makes existing licence numbers unreadable.

```powershell
$keyPath = Join-Path $HOME '.zenvia-licence.xml'
if (!(Test-Path -LiteralPath $keyPath)) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force | Export-Clixml -Path $keyPath -NoClobber
}
$env:LICENCE_ENCRYPTION_KEY = [System.Net.NetworkCredential]::new('', (Import-Clixml $keyPath)).Password
```

Run the block in the same PowerShell session before starting Maven. It reuses the saved key. Without the key, saving is disabled. Open /customer/profile from the customer dashboard. Each update requires the licence number again. ProfileService checks eligibility through a rental end date for future booking work. It does not check a government registry.

### Optional Google customer login

Create a web application OAuth client following [Google's OpenID Connect setup](https://developers.google.com/identity/openid-connect/openid-connect). Register this exact redirect URI for local use and adjust the port if needed.

```text
http://localhost:8080/login/oauth2/code/google
```

Set GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET. Use a Google test user with an email that is not registered locally. GoogleUserService accepts verified email addresses and identifies returning users by Google subject. A conflicting email blocks sign-in. Account linking is unavailable.

### Optional email verification

Use an authenticated STARTTLS SMTP provider with MAIL_HOST, MAIL_USERNAME (sender address), MAIL_PASSWORD and optionally MAIL_PORT (default 587). Customers and owners can request a code at /verify. Requests are limited to one per minute. Only the newest code works and it expires in 15 minutes. Google customers with verified emails skip this step.

### Start with both integrations

After the database and key setup, use the following in PowerShell. Omit any unused integration's variables and profile name. For example, dev,mail enables only SMTP alongside local development.

```powershell
$env:GOOGLE_CLIENT_ID = Read-Host 'Google client ID'
$env:GOOGLE_CLIENT_SECRET = [System.Net.NetworkCredential]::new('', (Read-Host 'Google client secret' -AsSecureString)).Password
$env:MAIL_HOST = Read-Host 'SMTP host'
$env:MAIL_USERNAME = Read-Host 'Sender address'
$env:MAIL_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'SMTP password' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'dev,google,mail'
mvn spring-boot:run
```

## Local accounts

Phase 3 adds session-based sign-in at /login. Register at /register/customer or /register/owner. Existing local accounts work without a schema change.

Spring Security handles POST /login. CustomUserDetailsService looks up the normalized email and supplies the stored BCrypt hash, role and enabled flag. SessionController redirects /dashboard to /customer/dashboard, /owner/dashboard or /admin/dashboard. SecurityConfig checks the role on each request. Use the dashboard button to sign out.

### Optional local administrator

After configuring the database below, stop the running server. Use a separate email and a unique password of at least 12 characters and at most 72 UTF-8 bytes. Run this once in PowerShell.

```powershell
$env:ADMIN_EMAIL = Read-Host 'Administrator email'
$env:ADMIN_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Administrator password' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'dev,bootstrap-admin'
try {
    mvn spring-boot:run
} finally {
    Remove-Item Env:ADMIN_EMAIL, Env:ADMIN_PASSWORD
    $env:SPRING_PROFILES_ACTIVE = 'dev'
}
```

Once startup completes, stop with Ctrl+C and start normally with the dev profile. The initializer leaves existing administrators unchanged and refuses to promote existing non-admin accounts.

Both forms use RegistrationRequest. RegistrationController checks the submitted fields and derives the account type from the URL. RegistrationService hashes the password with BCrypt and saves a User through UserRepository. The users table enforces unique email addresses, including during concurrent requests.

Use a password of at least 12 characters and at most 72 UTF-8 bytes. Owners also supply 10–15 phone digits with an optional leading +.

## Build and test

Open PowerShell in the directory containing pom.xml. Use JDK 21 and Maven 3.9+ or the included Maven wrapper. The first build needs internet access.

```powershell
mvn -version
mvn clean verify
```

Check that Maven reports Java 21. If necessary, set JAVA_HOME to your JDK directory in this shell first. To use the wrapper, replace mvn with .\mvnw.cmd.

Tests use the test profile and an in-memory H2 database. They start Spring, exercise the MVC and security filters, and render the templates. They do not verify a live MySQL server.

## Run locally

1. Start MySQL 8 and create an empty database using a MySQL administrative session.

   ```sql
   CREATE DATABASE zenvia CHARACTER SET utf8mb4;
   ```

2. Use a dedicated MySQL account with permission to create and manage tables in this database. Set the environment variables in the same PowerShell window used to launch Maven.

   ```powershell
   $env:SPRING_PROFILES_ACTIVE = 'dev'
   $env:DB_USERNAME = Read-Host 'MySQL username'
   $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
   mvn spring-boot:run
   ```

3. Open http://localhost:8080/ and check that the Zenvia homepage appears. Check that Flyway recorded versions 1 through 9 in the zenvia database.

   ```sql
   SELECT version, success FROM zenvia.flyway_schema_history;
   ```

4. Stop the server with Ctrl+C. Close the shell to discard the session variables.

The dev profile defaults DB_URL to jdbc:mysql://localhost:3306/zenvia and disables template caching. Set DB_URL explicitly for other hosts or when running without dev. PORT defaults to 8080. Keep credentials outside the project.

## How the pieces fit

ZenviaApplication starts Spring. SecurityConfig allows the homepage, registration forms, stylesheets and error dispatches. HomeController supplies the brand to templates/home.html. GlobalExceptionHandler logs unexpected controller failures and shows a generic error page.

Flyway manages schema changes under src/main/resources/db/migration. V1 establishes history without creating business tables. Add future changes in new versioned files. Hibernate validates the schema at startup.

The package root is com.zenvia.rental. Empty feature directories reserve space for future phases and may be omitted by source control until they contain files.
