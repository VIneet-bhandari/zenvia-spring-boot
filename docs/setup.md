# Local development

Use Java 21, Maven 3.9+ and MySQL 8. Run the commands from the directory containing `pom.xml`. The examples use Windows PowerShell. The [Windows hook](#optional-windows-setup-for-repeated-local-runs) is optional.

**If the hook is installed**, it selects `dev,google,mail` for `mvn spring-boot:run`. For manual profiles such as administrator setup, set `$env:MAVEN_SKIP_RC = '1'` and set `JAVA_HOME` to your JDK 21 folder in a separate PowerShell session. Check with `mvn -v`. Close that session to restore normal startup.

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

## Local accounts

Sign in at `/login`. Register at /register/customer or /register/owner. Existing local accounts work without a schema change.

Spring Security handles POST /login. CustomUserDetailsService looks up the normalized email and supplies the stored BCrypt hash, role and enabled flag. SessionController redirects /dashboard to /customer/dashboard, /owner/dashboard or /admin/dashboard. SecurityConfig checks the role on each request. Use the dashboard button to sign out.

Both forms use RegistrationRequest. RegistrationController checks the submitted fields and derives the account type from the URL. RegistrationService hashes the password with BCrypt and saves a User through UserRepository. The users table enforces unique email addresses, including during concurrent requests.

Use a password of at least 12 characters and at most 72 UTF-8 bytes. Owners also supply 10–15 phone digits with an optional leading +.

### Optional local administrator

After configuring the database above, stop the running server. Use a separate email and a unique password of at least 12 characters and at most 72 UTF-8 bytes. Run this once in PowerShell.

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

## Customer identity and integrations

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

Run the block in the same PowerShell session before starting Maven. It reuses the saved key. Without the key, saving is disabled. Open /customer/profile from the customer dashboard. Each update requires the licence number again. ProfileService checks eligibility through a rental end date when reserving. It does not check a government registry.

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

## Optional Windows setup for repeated local runs

If your Maven hook is already installed, run `mvn spring-boot:run` from the directory containing pom.xml. For a fresh Windows setup with Maven supporting mavenrc_pre.cmd, use the following steps.

1. Copy `scripts/windows/zenvia-settings.ps1` into `%LOCALAPPDATA%\Zenvia`. Keep this directory outside the project.
2. Copy `scripts/windows/mavenrc_pre.cmd.example` to `%USERPROFILE%\mavenrc_pre.cmd` and replace both directory placeholders with absolute paths without trailing slashes. Preserve any existing hook by merging the example into it.
3. Run `mvn spring-boot:run` from the project directory in PowerShell. Enter the MySQL, Google OAuth, Razorpay test and Gmail credentials at the prompts. The hook activates dev, google and mail. Mail delivery may process queued confirmations.

Windows PowerShell encrypts settings.dpapi for your local account. Programs running as you can decrypt it. Only use this hook with trusted project code. Keep the separate licence key described above for customer profile updates.

To replace the saved settings, run this in PowerShell.

```powershell
powershell.exe -NoProfile -File "$env:LOCALAPPDATA\Zenvia\zenvia-settings.ps1" -Mode Reset
```

The hook saves MySQL, Google OAuth, Razorpay test and Gmail settings. Supply `LICENCE_ENCRYPTION_KEY` separately when editing profiles. The optional webhook secret is also separate. See [payments](payments.md) and [email delivery](notifications.md).
