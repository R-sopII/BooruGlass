# Portable Android APK build script (all SDK/JDK/Gradle caches stay on D:\AndroidToolchain)
param(
    [switch]$NoBump
)
$ErrorActionPreference = 'Stop'

$env:JAVA_HOME = 'D:\AndroidToolchain\jdk17'
$env:ANDROID_HOME = 'D:\AndroidToolchain\sdk'
$env:ANDROID_SDK_ROOT = 'D:\AndroidToolchain\sdk'
$env:ANDROID_USER_HOME = 'D:\AndroidToolchain\android-home'
$env:GRADLE_USER_HOME = 'D:\AndroidToolchain\gradle-home'
$env:TEMP = 'D:\AndroidToolchain\tmp'
$env:TMP = 'D:\AndroidToolchain\tmp'
$env:JAVA_TOOL_OPTIONS = '-Dfile.encoding=UTF-8'
$env:PATH = "$env:JAVA_HOME\bin;D:\AndroidToolchain\gradle\bin;$env:PATH"

$versionFile = Join-Path $PSScriptRoot 'version.properties'
$versionBase = '0.0.2'
$currentCode = 11
if (Test-Path $versionFile) {
    foreach ($line in Get-Content $versionFile) {
        if ($line -match '^\s*VERSION_BASE\s*=\s*(.+?)\s*$') { $versionBase = $Matches[1] }
        if ($line -match '^\s*VERSION_CODE\s*=\s*(\d+)\s*$') { $currentCode = [int]$Matches[1] }
    }
}
$targetCode = if ($NoBump) { $currentCode } else { $currentCode + 1 }
$targetName = "$versionBase.$targetCode"
Write-Host "Building Android APK v$targetName (versionCode=$targetCode)..."

Push-Location $PSScriptRoot
try {
    & 'D:\AndroidToolchain\gradle\bin\gradle.bat' --no-daemon `
        "-PappVersionBase=$versionBase" `
        "-PappVersionCode=$targetCode" `
        testDebugUnitTest assembleRelease
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    # Persist incremented minor version only after successful release build
    if (-not $NoBump) {
        Set-Content -Path $versionFile -Encoding ASCII -Value @(
            "VERSION_BASE=$versionBase"
            "VERSION_CODE=$targetCode"
        )
    }

    $apkSrc = 'D:\AndroidToolchain\build-out\danbooru-grabber\app\outputs\apk\release\app-release.apk'
    $outDir = Join-Path (Split-Path $PSScriptRoot -Parent) 'build'
    New-Item -ItemType Directory -Force -Path $outDir | Out-Null
    $apkDst = Join-Path $outDir 'DanbooruGrabber.apk'
    Copy-Item -Force $apkSrc $apkDst

    Write-Host "APK Version: $targetName (versionCode=$targetCode)"
    $aapt2 = Get-ChildItem 'D:\AndroidToolchain\sdk\build-tools' -Recurse -Filter 'aapt2.exe' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($aapt2) {
        $badging = & $aapt2.FullName dump badging $apkDst | Select-String '^package:' | Select-Object -First 1
        if ($badging) { Write-Host $badging.Line }
    }
    Get-Item $apkDst | Select-Object FullName, Length, @{Name='SizeMB';Expression={[math]::Round($_.Length/1MB, 2)}}, LastWriteTime
} finally {
    Pop-Location
}
