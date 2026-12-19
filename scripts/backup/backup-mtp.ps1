# Read-only recursive backup of an MTP device via Windows Shell (no writes to device)
param(
  [string]$DeviceName = 'VORMOR-X5-pro',
  [string]$DestRoot   = 'D:\pen-backup\VORMOR-X5-pro',
  [int]$MaxDepth     = 8
)

$ErrorActionPreference = 'Continue'
$stamp = Get-Date -Format 'yyyy-MM-dd_HHmm'
$dest  = Join-Path $DestRoot $stamp
New-Item -ItemType Directory -Force -Path $dest | Out-Null

$log = Join-Path $dest '_backup.log'
function Log([string]$m) {
  $line = "[{0}] {1}" -f (Get-Date -Format 'HH:mm:ss'), $m
  $line | Tee-Object -FilePath $log -Append | Out-Host
}

$shell = New-Object -ComObject Shell.Application
$dev = $shell.NameSpace(17).Items() | Where-Object { $_.Name -eq $DeviceName }
if (-not $dev) { Log "DEVICE NOT FOUND: $DeviceName"; exit 1 }
$root = $dev.GetFolder
if (-not $root) { Log "DEVICE ROOT NOT BROWSABLE"; exit 1 }

$script:okCount = 0
$script:failCount = 0
$script:failList = @()
$script:bytes = 0

function Copy-OneFile {
  param($item, [string]$localDir)
  New-Item -ItemType Directory -Force -Path $localDir | Out-Null
  $name = $item.Name
  $target = Join-Path $localDir $name
  if (Test-Path -LiteralPath $target) { return $true }
  $ns = $shell.NameSpace($localDir)
  try { $ns.CopyHere($item, 0) } catch { }
  for ($i = 0; $i -lt 25; $i++) {
    Start-Sleep -Milliseconds 800
    if (Test-Path -LiteralPath $target) {
      $f = Get-Item -LiteralPath $target
      # wait until size stabilises
      Start-Sleep -Milliseconds 300
      $f2 = Get-Item -LiteralPath $target
      if ($f2.Length -eq $f.Length) {
        $script:okCount++
        $script:bytes += $f2.Length
        return $true
      }
    }
  }
  $script:failCount++
  $script:failList += $item.Name
  return $false
}

function Walk {
  param($folder, [string]$localDir, [int]$depth)
  if ($depth -gt $MaxDepth) { return }
  New-Item -ItemType Directory -Force -Path $localDir | Out-Null
  $items = @()
  try { $items = @($folder.Items()) } catch { Log "ENUM FAIL: $localDir"; return }
  foreach ($it in $items) {
    if ($it.IsFolder) {
      Walk -folder $it.GetFolder -localDir (Join-Path $localDir $it.Name) -depth ($depth + 1)
    } else {
      $r = Copy-OneFile -item $it -localDir $localDir
      if (-not $r) { Log ($("FAIL: " + $it.Name)) }
    }
  }
}

Log "=== backup start ==="
Log "device=$DeviceName dest=$dest"
foreach ($top in @($root.Items())) {
  Log ("--- top: " + $top.Name + " ---")
  $ld = Join-Path $dest $top.Name
  if ($top.IsFolder) {
    Walk -folder $top.GetFolder -localDir $ld -depth 0
  } else {
    Copy-OneFile -item $top -localDir $dest | Out-Null
  }
  Log ("    progress: ok={0} fail={1} bytes={2}" -f $script:okCount, $script:failCount, $script:bytes)
}
Log ("=== done ok={0} fail={1} totalMB={2} ===" -f $script:okCount, $script:failCount, [math]::Round($script:bytes/1MB,1))
if ($script:failList.Count -gt 0) { $script:failList | Out-File (Join-Path $dest '_failed.txt') -Encoding utf8 }
