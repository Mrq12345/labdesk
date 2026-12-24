param([int]$Port = 18080)
$ErrorActionPreference = 'Stop'
$jar = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot 'target/labdesk.jar'))
$listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
    Select-Object -First 1
if (!$listener) { return }
$process = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
if ($process.Name -ne 'java.exe' -or !$process.CommandLine.Contains($jar)) {
    throw "Process on port $Port is not LabDesk from this directory."
}
Stop-Process -Id $process.ProcessId
