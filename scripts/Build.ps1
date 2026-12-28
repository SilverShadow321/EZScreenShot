param()
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
if (-not $env:JAVA_HOME) { throw 'Set JAVA_HOME to JDK 17 or newer.' }
& (Join-Path $PSScriptRoot 'Initialize-Signing.ps1')
Push-Location $projectRoot
try {
    & .\gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'Build, unit tests or lint failed; no release prepared.' }
    $listing = Get-Content -Raw -LiteralPath app/build/outputs/apk/release/output-metadata.json | ConvertFrom-Json
    if (@($listing.elements).Count -ne 1 -or $listing.elements[0].outputFile -notmatch '^EZScreenShot-[A-Za-z0-9.+-]+-release\.apk$') { throw 'Unexpected release APK listing.' }
    $built = @(Get-Item -LiteralPath (Join-Path 'app/build/outputs/apk/release' $listing.elements[0].outputFile))
    $tools = Join-Path $env:ANDROID_HOME 'build-tools/36.0.0'
    & (Join-Path $tools 'apksigner.bat') verify --verbose $built[0].FullName
    if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
    $badging = @(& (Join-Path $tools 'aapt.exe') dump badging $built[0].FullName) -join "`n"
    if ($LASTEXITCODE -ne 0 -or $badging.Contains('application-debuggable')) { throw 'Invalid or debuggable release.' }
    $identity = [regex]::Match($badging, "package: name='com.silvershadow.ezscreenshot' versionCode='(\d+)' versionName='([^']+)'")
    if (-not $identity.Success) { throw 'Wrong package identity.' }
    $version = $identity.Groups[2].Value
    $artifacts = Join-Path $projectRoot 'artifacts'
    New-Item -ItemType Directory -Path $artifacts -Force | Out-Null
    $apk = Join-Path $artifacts "EZScreenShot-$version.apk"
    Copy-Item -LiteralPath $built[0].FullName -Destination $apk -Force
    $source = Join-Path $artifacts "EZScreenShot-$version-source.zip"
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    # Explicit source allowlist; never package keys, local properties, captures, APKs or caches.
    $inputs = @('app/src', 'app/build.gradle.kts', 'testtarget/src', 'testtarget/build.gradle.kts', 'gradle', 'gradlew', 'gradlew.bat', 'build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'scripts', 'third_party', 'README.md', 'LICENSE', 'NOTICE.md', 'AGENTS.md', 'docs/UPSTREAM_README.md', '.gitignore')
    $stream = [IO.File]::Open($source, [IO.FileMode]::Create)
    $zip = [IO.Compression.ZipArchive]::new($stream, [IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($inputPath in $inputs) {
            $resolved = Join-Path $projectRoot $inputPath
            if (-not (Test-Path -LiteralPath $resolved)) { throw "Missing source input: $inputPath" }
            $files = if (Test-Path -LiteralPath $resolved -PathType Container) { Get-ChildItem -LiteralPath $resolved -File -Recurse } else { Get-Item -LiteralPath $resolved }
            foreach ($file in $files) {
                $relative = $file.FullName.Substring($projectRoot.Length + 1).Replace('\', '/')
                if ($relative -match '(^|/)(\.private|build|\.gradle|\.git)(/|$)|\.(jks|keystore|apk|log)$') { throw "Unexpected private/build source input: $relative" }
                [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $file.FullName, $relative, [IO.Compression.CompressionLevel]::Optimal) | Out-Null
            }
        }
    } finally { $zip.Dispose(); $stream.Dispose() }
    $receipt = @{ package='com.silvershadow.ezscreenshot'; version=$version; versionCode=[int]$identity.Groups[1].Value; apkSha256=(Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant(); sourcePath=$source; sourceSha256=(Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash.ToLowerInvariant() }
    [IO.File]::WriteAllText((Join-Path $projectRoot '.private/validated-delivery.json'), ($receipt | ConvertTo-Json)+"`n", [Text.UTF8Encoding]::new($false))
    Write-Host "Verified local APK and matching source: $apk"
    Write-Host 'Publication is a separate audited step; this command does not upload.'
} finally { Pop-Location }
