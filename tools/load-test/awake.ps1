# Keeps a Windows computer awake for 2 hours 20 minutes. A run in which the computer slept does not count.
Add-Type -Name P -Namespace W -MemberDefinition '[DllImport("kernel32.dll")] public static extern uint SetThreadExecutionState(uint f);'
[W.P]::SetThreadExecutionState([uint32]"0x80000001") | Out-Null
Start-Sleep -Seconds 8400
