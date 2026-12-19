# Build the self-developed Android apps of VORMOR-X5-pro with raw Android
# build-tools (no Gradle project required).
#
# Requirements:
#   - JDK 17 (or 11+) with javac, keytool
#   - Android SDK build-tools (aapt2, d8, zipalign, apksigner)
#   - an android.jar from any installed platform (e.g. android-33)
#
# Example:
#   powershell -ExecutionPolicy Bypass -File scripts\build-apk.ps1 `
#     -JdkHome  D:\apk-build\jdk-17.0.12+7 `
#     -BuildTools D:\apk-build\android-14 `
#     -AndroidJar D:\apk-build\android-13\android.jar `
#     -App all
#
# QwenPen needs the two armeabi-v7a engine binaries in assets/:
#   apps\qwenpen\assets\llama-cli       (llama.cpp)
#   apps\qwenpen\assets\llama-mtmd-cli  (llama.cpp, multimodal)
# They are NOT committed here (large third-party binaries). Pass -AssetsDir
# with a folder holding them, or drop them into apps\qwenpen\assets before
# building. See docs\BUILDING.md.
param(
  [ValidateSet('qwenpen', 'memclear', 'gate', 'all')]
  [string]$App = 'all',
  [string]$JdkHome = $env:JAVA_HOME,
  [string]$BuildTools = $env:ANDROID_BUILD_TOOLS,
  [string]$AndroidJar = $env:ANDROID_JAR,
  [string]$AssetsDir = '',
  [string]$OutDir = '',
  [string]$RepoRoot = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'

if (-not $OutDir) { $OutDir = Join-Path $RepoRoot 'out' }
if (-not $JdkHome) { throw 'JDK not found: pass -JdkHome or set JAVA_HOME' }
if (-not $BuildTools) { throw 'Android build-tools not found: pass -BuildTools or set ANDROID_BUILD_TOOLS' }
if (-not $AndroidJar) { throw 'android.jar not found: pass -AndroidJar or set ANDROID_JAR' }

$javac = Join-Path $JdkHome 'bin\javac.exe'
$keytool = Join-Path $JdkHome 'bin\keytool.exe'
$aapt2 = Join-Path $BuildTools 'aapt2.exe'
$zipalign = Join-Path $BuildTools 'zipalign.exe'
$apksigner = Join-Path $BuildTools 'apksigner.bat'
$d8 = Join-Path $BuildTools 'd8.bat'
foreach ($tool in @($javac, $keytool, $aapt2, $zipalign, $apksigner, $d8, $AndroidJar)) {
  if (-not (Test-Path -LiteralPath $tool)) { throw "missing tool: $tool" }
}

$env:JAVA_HOME = $JdkHome
$env:PATH = (Join-Path $JdkHome 'bin') + ';' + $BuildTools + ';' + $env:PATH

$ks = Join-Path $RepoRoot 'debug.keystore'
if (-not (Test-Path -LiteralPath $ks)) {
  Write-Host 'generating debug.keystore (alias androiddebugkey, store/key pass: android)'
  & $keytool -genkeypair -v -keystore $ks -storepass android -keypass android `
    -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 `
    -dname 'CN=Android Debug,O=Android,C=US' | Out-Null
}

$apps = @{
  qwenpen  = @{ Dir = 'apps\qwenpen';  Name = 'QwenPen.apk';  Package = 'com.qwenpen';           HasRes = $true  }
  memclear = @{ Dir = 'apps\memclear'; Name = 'MemClear.apk'; Package = 'com.qwenpen.memclear';  HasRes = $true  }
  gate     = @{ Dir = 'apps\gate';     Name = 'Gate.apk';     Package = 'com.qwenpen.gate';      HasRes = $false }
}
$targets = if ($App -eq 'all') { @('qwenpen', 'memclear', 'gate') } else { @($App) }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

foreach ($key in $targets) {
  $def = $apps[$key]
  $appDir = Join-Path $RepoRoot $def.Dir
  $manifest = Join-Path $appDir 'AndroidManifest.xml'
  $resDir = Join-Path $appDir 'res'
  $work = Join-Path $OutDir ('build\' + $key)
  $gen = Join-Path $work 'gen'
  $classes = Join-Path $work 'classes'
  $dexDir = Join-Path $work 'dex'
  Remove-Item -Recurse -Force $work -ErrorAction SilentlyContinue
  New-Item -ItemType Directory -Force -Path $gen, $classes, $dexDir | Out-Null

  Write-Host "== $key ($($def.Package)) =="
  $resZip = Join-Path $work 'res.zip'
  if ($def.HasRes -and (Test-Path -LiteralPath $resDir)) {
    & $aapt2 compile --dir $resDir -o $resZip
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed for $key" }
  }

  $linkArgs = @('link', '-o', (Join-Path $work 'base.apk'), '-I', $AndroidJar,
    '--manifest', $manifest, '--java', $gen, '--auto-add-overlay',
    '--min-sdk-version', '21', '--target-sdk-version', '27')
  if (Test-Path -LiteralPath $resZip) { $linkArgs += @('-R', $resZip) }

  $assets = if ($AssetsDir) { $AssetsDir } else { Join-Path $appDir 'assets' }
  if ($key -eq 'qwenpen' -and (Test-Path -LiteralPath $assets)) {
    $linkArgs += @('-A', $assets)
    foreach ($need in 'llama-cli', 'llama-mtmd-cli') {
      if (-not (Test-Path -LiteralPath (Join-Path $assets $need))) {
        Write-Warning "QwenPen assets\$need missing: the built APK will start without that engine binary"
      }
    }
  }
  & $aapt2 @linkArgs
  if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed for $key" }

  $javaFiles = @(Get-ChildItem (Join-Path $appDir 'java'), $gen -Recurse -Filter *.java | ForEach-Object { $_.FullName })
  & $javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $AndroidJar -classpath $AndroidJar -d $classes @javaFiles
  if ($LASTEXITCODE -ne 0) { throw "javac failed for $key" }

  $classFiles = @(Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName })
  & $d8 --lib $AndroidJar --min-api 21 --output $dexDir @classFiles
  if ($LASTEXITCODE -ne 0) { throw "d8 failed for $key" }

  # Put classes.dex into the aapt2-linked APK.
  $baseApk = Join-Path $work 'base.apk'
  $zip = [System.IO.Compression.ZipFile]::Open($baseApk, 'Update')
  $old = $zip.GetEntry('classes.dex')
  if ($old) { $old.Delete() }
  [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, (Join-Path $dexDir 'classes.dex'), 'classes.dex') | Out-Null
  $zip.Dispose()

  $aligned = Join-Path $work 'aligned.apk'
  & $zipalign -f 4 $baseApk $aligned
  if ($LASTEXITCODE -ne 0) { throw "zipalign failed for $key" }

  $outApk = Join-Path $OutDir $def.Name
  & $apksigner sign --ks $ks --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey --out $outApk $aligned
  if ($LASTEXITCODE -ne 0) { throw "apksigner failed for $key" }
  Write-Host "   -> $outApk"
}

Write-Host 'build done'
