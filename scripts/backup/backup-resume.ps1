param(
  [string]$DeviceName = 'VORMOR-X5-pro',
  [string]$DestRoot   = 'D:\pen-backup\VORMOR-X5-pro\2026-11-14_1405'
)

$ErrorActionPreference = 'Continue'
$log = Join-Path $DestRoot '_resume.log'
function Log([string]$m) {
  $line = "[{0}] {1}" -f (Get-Date -Format 'HH:mm:ss'), $m
  $line | Out-File -FilePath $log -Append -Encoding utf8
  Write-Output $line
}

$shell = New-Object -ComObject Shell.Application
$dev = $shell.NameSpace(17).Items() | Where-Object { $_.Name -eq $DeviceName }
if (-not $dev) { Log "DEVICE NOT FOUND"; exit 1 }
$root = $dev.GetFolder
$internal = (@($root.Items()) | Where-Object { $_.Name -eq '内部共享存储空间' }).GetFolder
$sdCard   = (@($root.Items()) | Where-Object { $_.Name -eq 'SD卡' }).GetFolder

$script:copied = 0
$script:skipped = 0
$script:stalled = @()

function CopyFile($item, $localDir) {
  $target = Join-Path $localDir $item.Name
  if (Test-Path -LiteralPath $target) {
    $script:skipped++
    return
  }
  New-Item -ItemType Directory -Force -Path $localDir | Out-Null
  $ns = $shell.NameSpace($localDir)
  try { $ns.CopyHere($item, 0) } catch { }
  for ($i = 0; $i -lt 20; $i++) {
    Start-Sleep -Milliseconds 700
    if (Test-Path -LiteralPath $target) {
      $a = (Get-Item -LiteralPath $target).Length
      Start-Sleep -Milliseconds 250
      $b = (Get-Item -LiteralPath $target).Length
      if ($a -eq $b) { $script:copied++; return }
    }
  }
  $script:stalled += $item.Name
  Log ("  !! STALL: " + $item.Name)
}

function CopyFolder($folder, $localDir, $depth) {
  if ($depth -gt 6) { return }
  New-Item -ItemType Directory -Force -Path $localDir | Out-Null
  $items = @()
  try { $items = @($folder.Items()) } catch { Log ("  enum fail: " + $localDir); return }
  foreach ($it in $items) {
    if ($it.IsFolder) { CopyFolder $it.GetFolder (Join-Path $localDir $it.Name) ($depth+1) }
    else { CopyFile $it $localDir }
  }
}

$targets = @(
  @{ Base='internal'; Name='文本摘抄' },
  @{ Base='internal'; Name='record' },
  @{ Base='internal'; Name='msc' },
  @{ Base='internal'; Name='Download' },
  @{ Base='internal'; Name='sysyiyit' },
  @{ Base='internal'; Name='ivw' },
  @{ Base='internal'; Name='iflytek' },
  @{ Base='internal'; Name='backups' },
  @{ Base='internal'; Name='DCIM' },
  @{ Base='internal'; Name='Pictures' },
  @{ Base='internal'; Name='Music' },
  @{ Base='internal'; Name='Movies' },
  @{ Base='internal'; Name='Ringtones' },
  @{ Base='internal'; Name='Alarms' },
  @{ Base='internal'; Name='Notifications' },
  @{ Base='internal'; Name='Podcasts' },
  @{ Base='internal'; Name='baidu' },
  @{ Base='internal'; Name='TurboNet' },
  @{ Base='internal'; Name='cache' },
  @{ Base='internal'; Name='同步学习' },
  @{ Base='internal'; Name='Android' },
  @{ Base='internal'; Name='名师课堂' },
  @{ Base='sdcard';   Name='LOST.DIR' },
  @{ Base='sdcard';   Name='Android' },
  @{ Base='sdcard';   Name='名师课堂' },
  @{ Base='sdcard';   Name='同步学习' },
  @{ Base='sdcard';   Name='' }
)

Log "=== resume start ==="
foreach ($t in $targets) {
  $container = if ($t.Base -eq 'internal') { $internal } else { $sdCard }
  $subRoot   = if ($t.Base -eq 'internal') { '内部共享存储空间' } else { 'SD卡' }
  $localRoot = Join-Path $DestRoot $subRoot

  if ([string]::IsNullOrEmpty($t.Name)) {
    Log ("--- SD root (top-level files) ---")
    foreach ($it in @($container.Items())) {
      if (-not $it.IsFolder) { CopyFile $it $localRoot }
    }
    continue
  }

  $item = @($container.Items()) | Where-Object { $_.Name -eq $t.Name }
  if (-not $item) { Log ("--- skip (not found): " + $t.Name); continue }
  Log ("--- " + $t.Base + " / " + $t.Name + " ---")
  CopyFolder $item.GetFolder (Join-Path $localRoot $t.Name) 0
  Log ("    running: copied={0} skipped={1} stalled={2}" -f $script:copied, $script:skipped, $script:stalled.Count)
}
Log ("=== resume done: copied={0} skipped={1} stalled={2} ===" -f $script:copied, $script:skipped, $script:stalled.Count)
