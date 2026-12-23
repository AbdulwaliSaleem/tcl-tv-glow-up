# Puts the TV's original home screen back. Nothing was uninstalled, so this only switches it on again.
# Usage: powershell -ExecutionPolicy Bypass -File undo.ps1 -CleanYourTv <cleanyourtv folder> -TvHost <tv ip>
param([Parameter(Mandatory = $true)][string]$CleanYourTv, [Parameter(Mandatory = $true)][string]$TvHost, [string]$Stock = 'com.google.android.tvlauncher')
$env:TV_HOST = $TvHost
$py = "$CleanYourTv\tools\venv\Scripts\python.exe"; $tv = "$CleanYourTv\tools\tv.py"
& $py -I $tv "pm enable --user 0 $Stock"
if ($LASTEXITCODE) { Write-Host 'Could not reach the TV. Check that it is on, USB debugging is on, and the IP address is right.'; exit 1 }
& $py -I $tv "cmd package set-home-activity --user 0 $Stock/.MainActivity"
$now = & $py -I $tv 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME' | Select-Object -Last 1
if ("$now".Trim() -like "$Stock/*") { & $py -I $tv 'input keyevent KEYCODE_HOME' | Out-Null; Write-Host 'Done: the original home screen is back.' }
else { Write-Host "Home is still: $now"; exit 1 }
