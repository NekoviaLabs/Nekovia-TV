# Compare builds on the same Android TV. The specified ADB target alone is used.
# This script restarts Nekovia TV five times, then captures snapshots while
# the operator navigates. It does not install/uninstall apps or change settings.
[CmdletBinding()]
param(
  [Parameter(Mandatory=$true)][string]$Device,
  [string]$Adb = 'adb',
  [ValidateRange(1,20)][int]$Launches = 5,
  [string]$Output = (Join-Path $PWD ('nekovia-measure-' + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.txt'))
)
$ErrorActionPreference = 'Stop'
$Package = 'ru.nekovia.tv'
function Invoke-Tv([string[]]$Arguments) {
  $r = & $Adb -s $Device @Arguments 2>&1
  if ($LASTEXITCODE -ne 0) { throw ('ADB failed: ' + ($r -join "`n")) }
  return ($r | ForEach-Object { [string]$_ })
}
function Save-Lines([string[]]$Lines) {
  $Lines | Tee-Object -FilePath $Output -Append | Write-Host
}
if ((Invoke-Tv @('get-state')) -notcontains 'device') { throw 'TV is not connected / authorized.' }
if (-not ((Invoke-Tv @('shell','pm','path',$Package)) -match '^package:')) { throw 'Nekovia TV is not installed.' }
Save-Lines @('Nekovia TV benchmark', ('UTC: ' + (Get-Date).ToUniversalTime().ToString('o')), 'Use identical wallpaper, room count, favorite count and display settings for both runs.')
Save-Lines ((Invoke-Tv @('shell','dumpsys','package',$Package)) | Select-String 'versionName=|versionCode=|targetSdk=' | ForEach-Object {$_.Line.Trim()})
$times = @()
for ($i=1; $i -le $Launches; $i++) {
  $launch = Invoke-Tv @('shell','am','start','-W','-S','-a','android.intent.action.MAIN','-c','android.intent.category.HOME','-p',$Package)
  Save-Lines (@("Cold launch $i") + $launch)
  $launchText = $launch -join "`n"
  $elapsedMatch = [regex]::Match($launchText, 'TotalTime:\s*(\d+)')
  if ($launchText -notmatch 'Status:\s*ok' -or ($launchText -match 'LaunchState:' -and $launchText -notmatch 'LaunchState:\s*COLD') -or -not $elapsedMatch.Success) { throw 'Cold launch could not be measured; check the home screen and repeat.' }
  $times += [int]$elapsedMatch.Groups[1].Value
  Start-Sleep -Seconds 3
}
$sorted = @($times | Sort-Object)
$n=$sorted.Count; $median = if ($n % 2 -eq 1) {$sorted[[int][Math]::Floor($n/2)]} else {($sorted[$n/2-1]+$sorted[$n/2])/2}
Save-Lines @('Cold launch median: ' + $median + ' ms')
function Capture([string]$Stage) {
  Save-Lines @('',"=== $Stage ===")
  Save-Lines (Invoke-Tv @('shell','dumpsys','gfxinfo',$Package))
  Save-Lines (Invoke-Tv @('shell','dumpsys','meminfo',$Package))
  Save-Lines ((Invoke-Tv @('shell','dumpsys','cpuinfo')) | Where-Object {$_ -match [regex]::Escape($Package)})
}
function Run-Stage([string]$Name,[string]$Instruction) {
  Read-Host "Prepare: $Instruction. Press Enter to reset frame stats" | Out-Null
  Invoke-Tv @('shell','dumpsys','gfxinfo',$Package,'reset') | Out-Null
  Read-Host 'Perform the stated scenario, then press Enter to capture frames, RAM and CPU' | Out-Null
  Capture $Name
}
Invoke-Tv @('shell','dumpsys','gfxinfo',$Package,'reset') | Out-Null
Write-Host 'Leave the home screen idle for 60 seconds.'
Start-Sleep -Seconds 60
Capture 'Idle (60 s)'
Run-Stage 'Favorites' 'Home: move left/right repeatedly for 20 seconds, test wrapping'
Run-Stage 'All apps' 'Home: open All applications, navigate all four directions for 20 seconds, return Home'
Run-Stage 'Settings' 'Home: open Settings, move through left and right panels for 30 seconds; return Home'
Run-Stage 'Smart home' 'If enabled: open rooms, navigate for 20 seconds without actuating devices, return Home; otherwise press Enter twice and mark skipped'
Run-Stage 'Wallpaper' 'Open wallpaper settings, select a pre-downloaded wallpaper, return Home; use the same picture in both builds'
Write-Host "Saved: $Output"
