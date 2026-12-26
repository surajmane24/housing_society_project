# Keeps a Windows computer awake for 2 hours 30 minutes and writes the power state every minute (awake.ps1 > power.log).
# A run in which the computer slept (a gap in the lines) or lost mains power (not "Online") does not count.
Add-Type -AssemblyName System.Windows.Forms
Add-Type -Name P -Namespace W -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint f);'
[W.P]::SetThreadExecutionState([uint32]"0x80000001") | Out-Null
foreach ($minute in 0..150) {
    $power = [System.Windows.Forms.SystemInformation]::PowerStatus
    "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') $($power.PowerLineStatus) battery $([int]($power.BatteryLifePercent * 100)) %"
    Start-Sleep -Seconds 60
}
