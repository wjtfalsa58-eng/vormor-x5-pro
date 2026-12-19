$ErrorActionPreference = 'Continue'
$vpy  = 'D:\mtk-tools\venv\Scripts\python.exe'
$work = 'D:\mtk-tools\mtkclient-main'
$log  = 'D:\mtk-tools\preloader_sweep.log'
$tmp  = 'D:\mtk-tools\_sweep'
New-Item -ItemType Directory -Force -Path $tmp | Out-Null

function Log($m) { $line = "[{0}] {1}" -f (Get-Date -Format 'HH:mm:ss'), $m; $line | Out-File $log -Append -Encoding utf8; Write-Output $line }

"=== sweep start $(Get-Date -Format 'HH:mm:ss') ===" | Out-File $log -Encoding utf8

# 1) wait for a BROM device (VID_0E8D, PID_0003 or 2000)
Log "waiting for BROM device..."
$ready = $false
for ($i = 0; $i -lt 300; $i++) {
  $d = Get-PnpDevice -PresentOnly -ErrorAction SilentlyContinue | Where-Object { $_.InstanceId -like '*VID_0E8D&PID_0003*' -or $_.InstanceId -like '*VID_0E8D&PID_2000*' }
  if ($d) { Log ("device detected: " + $d.InstanceId); $ready = $true; break }
  Start-Sleep -Seconds 2
}
if (-not $ready) { Log "no device appeared, abort"; exit 1 }
Start-Sleep -Seconds 2

# 2) sweep
$files = Get-ChildItem (Join-Path $work 'mtkclient\Loader\Preloader') -Filter '*.bin' | Where-Object { $_.Name -match '6580' } | Sort-Object Name
Log ("candidates: " + $files.Count)

$env:PATH = "D:\mtk-tools\venv;D:\mtk-tools\venv\Scripts;C:\Windows\System32;" + $env:PATH
$idx = 0
foreach ($f in $files) {
  $idx++
  $outF = Join-Path $tmp 'o.txt'
  $errF = Join-Path $tmp 'e.txt'
  Remove-Item $outF,$errF -Force -ErrorAction SilentlyContinue
  $args = @('mtk.py','printgpt','--preloader', $f.FullName, '--loglevel','INFO')
  $proc = Start-Process -FilePath $vpy -ArgumentList $args -WorkingDirectory $work -RedirectStandardOutput $outF -RedirectStandardError $errF -PassThru -NoNewWindow
  $done = $proc.WaitForExit(75000)
  if (-not $done) { try { $proc.Kill() } catch {} ; Start-Sleep -Seconds 1 }
  $txt = ''
  if (Test-Path $outF) { $txt += (Get-Content $outF -Raw -ErrorAction SilentlyContinue) }
  if (Test-Path $errF) { $txt += (Get-Content $errF -Raw -ErrorAction SilentlyContinue) }

  $ok = ($txt -match 'GPT Table|Number of partitions|Partition Name') -and ($txt -notmatch 'EMI Config not accepted') -and ($txt -notmatch 'Failed to upload da')
  $reason = if ($txt -match 'EMI Config not accepted') { 'EMI rejected' }
            elseif ($txt -match 'Failed to upload da') { 'DA upload failed' }
            elseif ($txt -match 'Preloader error') { 'preloader error' }
            elseif ($ok) { 'SUCCESS' }
            else { 'unknown' }
  Log ("[{0}/{1}] {2,-52} => {3}" -f $idx, $files.Count, $f.Name, $reason)

  if ($ok) {
    Log "*** SUCCESS with: $($f.Name) ***"
    $txt | Out-File (Join-Path $tmp 'success_output.txt') -Encoding utf8
    break
  }
  Start-Sleep -Seconds 2
}
Log ("=== sweep end $(Get-Date -Format 'HH:mm:ss') ===")
