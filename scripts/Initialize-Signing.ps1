$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$privateDir = Join-Path $projectRoot '.private'
$properties = Join-Path $privateDir 'release-keystore.properties'
if (Test-Path -LiteralPath $properties) { return }
New-Item -ItemType Directory -Path $privateDir -Force | Out-Null
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to JDK 17 or newer.' }
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
$keyPath = Join-Path $privateDir 'release.jks'
if (Test-Path -LiteralPath $keyPath) { throw 'A key exists without its properties. Restore the private backup; do not replace the key.' }
$keyBytes = New-Object byte[] 36
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
try { $rng.GetBytes($keyBytes) } finally { $rng.Dispose() }
$env:EZSS_STORE_PASS = [Convert]::ToBase64String($keyBytes)
try {
    $oldPreference = $ErrorActionPreference
    $ErrorActionPreference = 'Continue' # keytool writes normal progress to stderr on Windows PowerShell.
    $keytoolOutput = & $keytool -genkeypair -keystore $keyPath -storetype JKS -alias ezscreenshot -keyalg RSA -keysize 3072 -validity 10000 -storepass:env EZSS_STORE_PASS -keypass:env EZSS_STORE_PASS -dname 'CN=EZ ScreenShot, OU=EZ Apps, O=Silver Shadow, C=IL' 2>&1
    $keyExit = $LASTEXITCODE
    $ErrorActionPreference = $oldPreference
    if ($keyExit -ne 0) { throw 'Release key generation failed.' }
    # Generated secret material, never source code or a public artifact.
    [IO.File]::WriteAllText($properties, "storeFile=.private/release.jks`nstorePassword=$env:EZSS_STORE_PASS`nkeyAlias=ezscreenshot`nkeyPassword=$env:EZSS_STORE_PASS`n", [Text.UTF8Encoding]::new($false))
    Write-Host 'Created the separate EZ ScreenShot release identity. Back up .private securely.'
} finally { Remove-Item Env:EZSS_STORE_PASS -ErrorAction SilentlyContinue; [Array]::Clear($keyBytes, 0, $keyBytes.Length) }
