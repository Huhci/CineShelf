#requires -Version 5.1
<#
.SYNOPSIS
    Builds CineShelf-v0.3.1.apk without Gradle, using only the Android SDK
    build-tools (aapt2, d8, zipalign, apksigner) and a JDK (javac, jar, keytool).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File .\build.ps1
    powershell -ExecutionPolicy Bypass -File .\build.ps1 -JdkHome "C:\Program Files\Java\jdk-17" -SdkRoot "$env:LOCALAPPDATA\Android\Sdk"
#>
param(
    [string]$JdkHome = $env:JAVA_HOME,
    [string]$SdkRoot = $env:ANDROID_HOME,
    [string]$Python = "",
    [int]$VersionCode = 5,
    [string]$VersionName = "0.3.1"
)

$ErrorActionPreference = "Stop"

function Write-Step([string]$Message) {
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Invoke-Tool {
    param(
        [string]$Exe,
        [string[]]$ToolArgs,
        [string]$Label
    )
    & $Exe @ToolArgs
    if ($LASTEXITCODE -ne 0) {
        throw "$Label failed (exit code $LASTEXITCODE)"
    }
}

$root = $PSScriptRoot
$appDir = Join-Path $root "app\src\main"
$resDir = Join-Path $appDir "res"
$javaDir = Join-Path $appDir "java"
$manifest = Join-Path $appDir "AndroidManifest.xml"
$buildDir = Join-Path $root "build"
$genDir = Join-Path $buildDir "gen"
$classesDir = Join-Path $buildDir "classes"
$dexDir = Join-Path $buildDir "dex"
$distDir = Join-Path $root "dist"
$keystoreDir = Join-Path $root "keystore"
$keystore = Join-Path $keystoreDir "debug.keystore"
$outApk = Join-Path $distDir ("CineShelf-v{0}.apk" -f $VersionName)

# ---------------------------------------------------------------------------
# Locate JDK
# ---------------------------------------------------------------------------
$jdkCandidates = @()
if ($JdkHome) { $jdkCandidates += $JdkHome }
$jdkCandidates += (Join-Path $env:TEMP "opencode\jdk")
$resolvedJdk = $null
foreach ($candidate in $jdkCandidates) {
    if (-not $candidate -or -not (Test-Path $candidate)) { continue }
    if (Test-Path (Join-Path $candidate "bin\javac.exe")) {
        $resolvedJdk = $candidate
        break
    }
    if (Test-Path (Join-Path $candidate "bin")) {
        continue
    }
    $children = @(Get-ChildItem -Path $candidate -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName "bin\javac.exe") } |
        Sort-Object Name -Descending)
    if ($children.Count -gt 0) {
        $resolvedJdk = $children[0].FullName
        break
    }
}
if (-not $resolvedJdk) {
    $cmd = Get-Command javac.exe -ErrorAction SilentlyContinue
    if ($cmd) {
        $resolvedJdk = Split-Path (Split-Path $cmd.Source -Parent) -Parent
    }
}
if (-not $resolvedJdk) {
    throw "JDK not found. Set JAVA_HOME to a JDK 17+ installation or pass -JdkHome."
}
$JdkHome = $resolvedJdk.TrimEnd('\')
$java = Join-Path $JdkHome "bin\java.exe"
$javac = Join-Path $JdkHome "bin\javac.exe"
$jar = Join-Path $JdkHome "bin\jar.exe"
$keytool = Join-Path $JdkHome "bin\keytool.exe"

# ---------------------------------------------------------------------------
# Locate Android SDK
# ---------------------------------------------------------------------------
if (-not $SdkRoot) { $SdkRoot = $env:ANDROID_SDK_ROOT }
if (-not $SdkRoot) { $SdkRoot = Join-Path $env:LOCALAPPDATA "Android\Sdk" }
if (-not (Test-Path $SdkRoot)) {
    throw "Android SDK not found at '$SdkRoot'. Set ANDROID_HOME / ANDROID_SDK_ROOT or pass -SdkRoot."
}

$buildToolsRoot = Join-Path $SdkRoot "build-tools"
if (-not (Test-Path $buildToolsRoot)) {
    throw "Android SDK build-tools not found under $buildToolsRoot"
}
$buildToolsDir = @(Get-ChildItem -Path $buildToolsRoot -Directory |
    Where-Object { Test-Path (Join-Path $_.FullName "aapt2.exe") } |
    Sort-Object Name -Descending) | Select-Object -First 1
if (-not $buildToolsDir) {
    throw "No usable build-tools directory (with aapt2.exe) found under $buildToolsRoot"
}
$buildTools = $buildToolsDir.FullName
$aapt2 = Join-Path $buildTools "aapt2.exe"
$zipalign = Join-Path $buildTools "zipalign.exe"
$d8Jar = Join-Path $buildTools "lib\d8.jar"
$apksignerJar = Join-Path $buildTools "lib\apksigner.jar"

$platformsRoot = Join-Path $SdkRoot "platforms"
$platformDir = $null
if (Test-Path (Join-Path $platformsRoot "android-36\android.jar")) {
    $platformDir = Join-Path $platformsRoot "android-36"
} else {
    $platform = @(Get-ChildItem -Path $platformsRoot -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName "android.jar") } |
        Sort-Object @{ Expression = { if ($_.Name -match 'android-(\d+)') { [int]$Matches[1] } else { 0 } } } -Descending) |
        Select-Object -First 1
    if ($platform) { $platformDir = $platform.FullName }
}
if (-not $platformDir) {
    throw "No Android platform (android.jar) found under $platformsRoot"
}
$androidJar = Join-Path $platformDir "android.jar"
$minSdk = 26
$targetSdk = 36

# ---------------------------------------------------------------------------
# Locate Python (used only to append classes.dex to the APK)
# ---------------------------------------------------------------------------
if (-not $Python) {
    $pyCmd = Get-Command python.exe -ErrorAction SilentlyContinue
    if ($pyCmd) {
        $Python = $pyCmd.Source
    } elseif (Test-Path "D:\Python\python.exe") {
        $Python = "D:\Python\python.exe"
    }
}
if (-not $Python -or -not (Test-Path $Python)) {
    throw "Python 3 not found. Install Python or pass -Python <path-to-python.exe>."
}
$addDexScript = Join-Path $root "tools\add_dex.py"

Write-Host "JDK        : $JdkHome"
Write-Host "Build-tools: $buildTools"
Write-Host "Platform   : $platformDir"
Write-Host "Python     : $Python"

# ---------------------------------------------------------------------------
# Prepare directories
# ---------------------------------------------------------------------------
if (Test-Path $buildDir) {
    Remove-Item -Path $buildDir -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $genDir, $classesDir, $dexDir, $distDir, $keystoreDir | Out-Null

# ---------------------------------------------------------------------------
# 1. Compile resources
# ---------------------------------------------------------------------------
Write-Step "Compiling resources (aapt2 compile)"
$compiledRes = Join-Path $buildDir "res.zip"
Invoke-Tool -Exe $aapt2 -ToolArgs @("compile", "--dir", $resDir, "-o", $compiledRes) -Label "aapt2 compile"

# ---------------------------------------------------------------------------
# 2. Link resources -> base APK + R.java
# ---------------------------------------------------------------------------
Write-Step "Linking resources (aapt2 link)"
$baseApk = Join-Path $buildDir "base.apk"
Invoke-Tool -Exe $aapt2 -ToolArgs @(
    "link",
    "-o", $baseApk,
    "-I", $androidJar,
    "--manifest", $manifest,
    "-R", $compiledRes,
    "--java", $genDir,
    "--auto-add-overlay",
    "--min-sdk-version", "$minSdk",
    "--target-sdk-version", "$targetSdk",
    "--version-code", "$VersionCode",
    "--version-name", "$VersionName"
) -Label "aapt2 link"

# ---------------------------------------------------------------------------
# 3. Compile Java sources
# ---------------------------------------------------------------------------
Write-Step "Compiling Java sources (javac)"
$sources = @()
$sources += @(Get-ChildItem -Path $javaDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem -Path $genDir -Recurse -Filter "*.java" | ForEach-Object { $_.FullName })
if ($sources.Count -eq 0) {
    throw "No Java sources found under $javaDir"
}
$javacArgs = @(
    "-encoding", "UTF-8",
    "-source", "8",
    "-target", "8",
    "-Xlint:-options",
    "-bootclasspath", $androidJar,
    "-classpath", $androidJar,
    "-d", $classesDir
) + $sources
Invoke-Tool -Exe $javac -ToolArgs $javacArgs -Label "javac"

# ---------------------------------------------------------------------------
# 4. Dex classes (d8)
# ---------------------------------------------------------------------------
Write-Step "Converting bytecode to DEX (d8)"
$classesJar = Join-Path $buildDir "classes.jar"
Invoke-Tool -Exe $jar -ToolArgs @("cf", $classesJar, "-C", $classesDir, ".") -Label "jar"
Invoke-Tool -Exe $java -ToolArgs @(
    "-cp", $d8Jar,
    "com.android.tools.r8.D8",
    "--debug",
    "--min-api", "$minSdk",
    "--lib", $androidJar,
    "--output", $dexDir,
    $classesJar
) -Label "d8"
$dexFile = Join-Path $dexDir "classes.dex"
if (-not (Test-Path $dexFile)) {
    throw "d8 did not produce $dexFile"
}

# ---------------------------------------------------------------------------
# 5. Add classes.dex into the APK
# ---------------------------------------------------------------------------
Write-Step "Packaging APK (adding classes.dex)"
Invoke-Tool -Exe $Python -ToolArgs @($addDexScript, $baseApk, $dexFile) -Label "packaging"

# ---------------------------------------------------------------------------
# 6. Align (must happen before signing)
# ---------------------------------------------------------------------------
Write-Step "Aligning APK (zipalign)"
$alignedApk = Join-Path $buildDir "aligned.apk"
Invoke-Tool -Exe $zipalign -ToolArgs @("-f", "4", $baseApk, $alignedApk) -Label "zipalign"

# ---------------------------------------------------------------------------
# 7. Debug keystore (created once, reused for upgrades)
# ---------------------------------------------------------------------------
if (-not (Test-Path $keystore)) {
    Write-Step "Creating debug keystore (keytool)"
    Invoke-Tool -Exe $keytool -ToolArgs @(
        "-genkeypair",
        "-keystore", $keystore,
        "-storepass", "android",
        "-keypass", "android",
        "-alias", "androiddebugkey",
        "-keyalg", "RSA",
        "-keysize", "2048",
        "-validity", "10000",
        "-dname", "CN=CineShelf, OU=Debug, O=CineShelf, C=CN",
        "-noprompt"
    ) -Label "keytool"
}

# ---------------------------------------------------------------------------
# 8. Sign (APK Signature Scheme v1 + v2 + v3)
# ---------------------------------------------------------------------------
Write-Step "Signing APK (apksigner)"
if (Test-Path $outApk) {
    Remove-Item -Path $outApk -Force
}
Invoke-Tool -Exe $java -ToolArgs @(
    "-cp", $apksignerJar,
    "com.android.apksigner.ApkSignerTool",
    "sign",
    "--ks", $keystore,
    "--ks-key-alias", "androiddebugkey",
    "--ks-pass", "pass:android",
    "--key-pass", "pass:android",
    "--out", $outApk,
    $alignedApk
) -Label "apksigner sign"

Write-Step "Verifying APK signature"
Invoke-Tool -Exe $java -ToolArgs @(
    "-cp", $apksignerJar,
    "com.android.apksigner.ApkSignerTool",
    "verify",
    "--verbose",
    $outApk
) -Label "apksigner verify"

# ---------------------------------------------------------------------------
# 9. Summary
# ---------------------------------------------------------------------------
$aaptDump = & $aapt2 dump badging $outApk 2>$null | Select-Object -First 1
$sizeKb = [math]::Round((Get-Item $outApk).Length / 1KB, 1)
Write-Host ""
Write-Host "Build succeeded." -ForegroundColor Green
Write-Host "APK   : $outApk"
Write-Host "Size  : $sizeKb KB"
if ($aaptDump) { Write-Host "Badge : $aaptDump" }
