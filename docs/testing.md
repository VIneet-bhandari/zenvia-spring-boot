# Testing

## Build and test

Open PowerShell in the directory containing pom.xml. Use JDK 21 and Maven 3.9+ or the included Maven wrapper. The first build needs internet access.

```powershell
mvn -version
mvn clean verify
```

Check that Maven reports Java 21. If necessary, set JAVA_HOME to your JDK directory in this shell first. To use the wrapper, replace mvn with .\mvnw.cmd.

Tests use the test profile and an in-memory H2 database. They start Spring, exercise the MVC and security filters, and render the templates. The default run uses H2. The workflow below adds a separate MySQL check.

## GitHub Actions

The workflow in `.github/workflows/verify.yml` runs on pushes, pull requests and manual dispatch. Open the repository's Actions tab and select **Verify Zenvia** to inspect a run.

1. Java 21 and Maven run `mvn verify` against H2. This includes checks for the public assets, guest and customer navigation, access to staff pages, and the existing application tests.
2. The job repeats the reservation and payment tests against a fresh MySQL 8.0 service. Flyway applies the migrations before the tests. The second run checks booking concurrency and payment processing on the same database engine used by the application.

The workflow uses disposable database credentials, a simulated payment gateway and test mail delivery. It needs no personal settings or GitHub secrets. For local verification, use `mvn verify` without datasource overrides. Never point these tests at the development or production database because they write test records.

## Manual checks

1. Search approved shops by city, PIN code or name. Try an unmatched search, clear it and change the sort order. Search and sorting run in the browser over the loaded shops.
2. Open a shop, filter by vehicle type and switch photos on a vehicle with multiple images.
3. Check calendar availability and the price for selected dates. Use Razorpay test mode for any checkout.
4. On a phone, open the navigation menu and check each role's dashboard using its own account.

For a complete demo, [register separate accounts](setup.md#local-accounts), [publish a sample shop](architecture.md#shop-reviews), [make a hold](bookings.md#temporary-reservations), [pay in test mode](payments.md) and [check delivery](notifications.md).
