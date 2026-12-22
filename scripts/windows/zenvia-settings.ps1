param([ValidateSet('Ensure','Load','Reset')][string]$Mode='Ensure')
$ErrorActionPreference = 'Stop'
$file = Join-Path $PSScriptRoot 'settings.dpapi'
function Read-Setting([string]$Label,[switch]$Secret) {
    do {
        if ($Secret) {
            $value = [PSCredential]::new('local',(Read-Host $Label -AsSecureString)).GetNetworkCredential().Password
        } else {
            $value = (Read-Host $Label).Trim()
        }
    } while ([string]::IsNullOrWhiteSpace($value))
    return $value
}
if ($Mode -eq 'Load') {
    if (![Console]::IsOutputRedirected) { throw 'Only load settings through the Maven launcher.' }
    [Console]::OutputEncoding = [Text.Encoding]::GetEncoding([Console]::InputEncoding.CodePage)
    $encrypted = [IO.File]::ReadAllText($file)
    $plain = [PSCredential]::new('local',($encrypted | ConvertTo-SecureString)).GetNetworkCredential().Password
    $settings = $plain | ConvertFrom-Json
    foreach ($item in $settings.PSObject.Properties) {
        if ($item.Name -notin @('DB_USERNAME','DB_PASSWORD','GOOGLE_CLIENT_ID','GOOGLE_CLIENT_SECRET','RAZORPAY_KEY_ID','RAZORPAY_KEY_SECRET','MAIL_USERNAME','MAIL_PASSWORD')) { throw 'Invalid settings' }
        "$($item.Name)=$($item.Value)"
    }
    exit 0
}
if ($Mode -eq 'Ensure' -and (Test-Path -LiteralPath $file)) { exit 0 }
Write-Host 'Zenvia local setup. Enter your working credentials once. Passwords and secrets are hidden.'
$settings = [ordered]@{}
$settings.DB_USERNAME = Read-Setting 'MySQL username'
$settings.DB_PASSWORD = Read-Setting 'MySQL password' -Secret
$settings.GOOGLE_CLIENT_ID = Read-Setting 'Google OAuth client ID'
$settings.GOOGLE_CLIENT_SECRET = (Read-Setting 'Google OAuth client secret' -Secret).Trim()
do {
    $settings.RAZORPAY_KEY_ID = Read-Setting 'Razorpay test key ID (rzp_test_...)'
} until ($settings.RAZORPAY_KEY_ID -cmatch '^rzp_test_\S+$')
$settings.RAZORPAY_KEY_SECRET = (Read-Setting 'Matching Razorpay test secret' -Secret).Trim()
$settings.MAIL_USERNAME = Read-Setting 'Gmail address'
do {
    $settings.MAIL_PASSWORD = (Read-Setting 'Gmail app password (16 characters)' -Secret) -replace '\s',''
} until ($settings.MAIL_PASSWORD.Length -eq 16)
$json = $settings | ConvertTo-Json -Compress
$encrypted = ConvertFrom-SecureString (ConvertTo-SecureString $json -AsPlainText -Force)
[IO.File]::WriteAllText("$file.new",$encrypted)
if (Test-Path -LiteralPath $file) { [IO.File]::Replace("$file.new",$file,"$file.old"); [IO.File]::Delete("$file.old") }
else { [IO.File]::Move("$file.new",$file) }
Write-Host 'Encrypted Zenvia settings saved for this Windows account.'
