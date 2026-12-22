param([string]$Jdk = 'C:\Program Files\Android\Android Studio1\jbr', [switch]$SkipPayments, [switch]$RefreshPaymentKeys)

$ErrorActionPreference = 'Stop'
if (!(Test-Path "$Jdk\bin\javac.exe")) {
    throw 'Pass the Java 21 installation directory using -Jdk.'
}

function Read-ZenviaSetting([string]$Label, [switch]$Secret) {
    do {
        if ($Secret) {
            $value = [PSCredential]::new('local', (Read-Host $Label -AsSecureString)).GetNetworkCredential().Password
        } else {
            $value = (Read-Host $Label).Trim()
        }
    } while ([string]::IsNullOrWhiteSpace($value))
    return $value
}

Push-Location $PSScriptRoot
try {
    $env:JAVA_HOME = $Jdk
    $env:SPRING_PROFILES_ACTIVE = 'dev,google,mail'
    if (!$env:DB_USERNAME) { $env:DB_USERNAME = Read-ZenviaSetting 'MySQL username for zenvia' }
    if (!$env:DB_PASSWORD) { $env:DB_PASSWORD = Read-ZenviaSetting 'MySQL password' -Secret }
    if (!$env:GOOGLE_CLIENT_ID) { $env:GOOGLE_CLIENT_ID = Read-ZenviaSetting 'Google OAuth client ID' }
    if (!$env:GOOGLE_CLIENT_SECRET) { $env:GOOGLE_CLIENT_SECRET = Read-ZenviaSetting 'Google OAuth client secret' -Secret }
    if ($SkipPayments) {
        $env:RAZORPAY_KEY_ID = $null
        $env:RAZORPAY_KEY_SECRET = $null
    } else {
        if ($RefreshPaymentKeys) { $env:RAZORPAY_KEY_ID = $null }
        while ($env:RAZORPAY_KEY_ID -cnotmatch '^rzp_test_\S+$') {
            $env:RAZORPAY_KEY_ID = Read-ZenviaSetting 'Razorpay test key ID (starts with rzp_test_)'
            $env:RAZORPAY_KEY_SECRET = $null
        }
        if ([string]::IsNullOrWhiteSpace($env:RAZORPAY_KEY_SECRET)) {
            $env:RAZORPAY_KEY_SECRET = (Read-ZenviaSetting 'Matching Razorpay test key secret' -Secret).Trim()
        }
    }
    $env:MAIL_HOST = 'smtp.gmail.com'
    $env:MAIL_PORT = '587'
    if (!$env:MAIL_USERNAME) { $env:MAIL_USERNAME = Read-ZenviaSetting 'Gmail address' }
    $env:MAIL_PASSWORD = (Read-ZenviaSetting 'New Gmail app password' -Secret) -replace ' ', ''
    mvn spring-boot:run
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
