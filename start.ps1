param(
    [string]$Runtime = $(if ($env:LAB_RUNTIME) { $env:LAB_RUNTIME } else { Join-Path $PSScriptRoot '.runtime' }),
    [string]$MySqlHome = $env:LAB_MYSQL_HOME,
    [string]$RedisHome = $env:LAB_REDIS_HOME,
    [int]$Port = 18080
)
$ErrorActionPreference = 'Stop'
$jar = (Resolve-Path (Join-Path $PSScriptRoot 'target/labdesk.jar')).Path
$runtimePath = [IO.Path]::GetFullPath($Runtime)
New-Item -ItemType Directory -Force -Path $runtimePath | Out-Null
$dataPath = Join-Path $runtimePath 'mysql-data'
$redisData = Join-Path $runtimePath 'redis-data'
$stateFile = Join-Path $runtimePath 'local-database.dpapi'
$initFile = Join-Path $runtimePath 'mysql-bootstrap.sql'

function Find-Server([int]$ListenPort, [string]$Executable, [string]$Marker) {
    $listener = Get-NetTCPConnection -State Listen -LocalPort $ListenPort -ErrorAction SilentlyContinue |
        Select-Object -First 1
    if (!$listener) { return $false }
    $process = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
    if ($process.Name -ne $Executable -or !$process.CommandLine.Contains($Marker)) {
        throw "Port $ListenPort is already in use by another process."
    }
    return $true
}

function Test-Http([int]$ListenPort) {
    try {
        return (Invoke-RestMethod "http://127.0.0.1:$ListenPort/api/health" -TimeoutSec 2).status -eq 'UP'
    } catch { return $false }
}

if (Find-Server $Port 'java.exe' $jar) {
    if (!(Test-Http $Port)) { throw 'Existing LabDesk instance failed health check.' }
    Write-Output "LabDesk http://127.0.0.1:$Port/"
    exit 0
}

$mysqlRunning = Find-Server 3307 'mysqld.exe' $dataPath
$redisRunning = Find-Server 6379 'redis-server.exe' $redisData

if (!$mysqlRunning -and !$MySqlHome) {
    throw 'MySQL is not listening on 127.0.0.1:3307. Set LAB_MYSQL_HOME or start MySQL/Redis externally and run: java -jar target/labdesk.jar'
}
if (!$redisRunning -and !$RedisHome) {
    throw 'Redis is not listening on 127.0.0.1:6379. Set LAB_REDIS_HOME or start MySQL/Redis externally and run: java -jar target/labdesk.jar'
}

if (!(Test-Path $stateFile)) {
    if ((Test-Path "$dataPath/mysql") -or $mysqlRunning) { throw 'Database exists but local credential file is missing.' }
    $appPassword = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    $rootPassword = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
    @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPassword';
CREATE DATABASE IF NOT EXISTS labdesk CHARACTER SET utf8mb4;
CREATE USER IF NOT EXISTS 'labdesk'@'127.0.0.1' IDENTIFIED BY '$appPassword';
GRANT SELECT, INSERT, UPDATE, CREATE, INDEX ON labdesk.* TO 'labdesk'@'127.0.0.1';
"@ | Set-Content -LiteralPath $initFile -Encoding ascii
    ConvertTo-SecureString $appPassword -AsPlainText -Force | ConvertFrom-SecureString |
        Set-Content -LiteralPath $stateFile
} else {
    $appPassword = [System.Net.NetworkCredential]::new('', (Get-Content -LiteralPath $stateFile |
        ConvertTo-SecureString)).Password
}

if (!$mysqlRunning) {
    $mysql = Join-Path $MySqlHome 'bin/mysqld.exe'
    if (!(Test-Path "$dataPath/mysql")) {
        if (!(Test-Path $initFile)) { throw 'Missing database bootstrap SQL.' }
        $initArgs = @('--no-defaults', '--initialize-insecure', ('--basedir="' + $MySqlHome + '"'),
            ('--datadir="' + $dataPath + '"'), '--console')
        $initialized = Start-Process -FilePath $mysql -ArgumentList $initArgs -WindowStyle Hidden -Wait -PassThru -RedirectStandardOutput "$runtimePath/mysql-init.log" -RedirectStandardError "$runtimePath/mysql-init-error.log"
        if ($initialized.ExitCode -ne 0) { throw "MySQL initialization failed. Check $runtimePath/mysql-init-error.log" }
    }
    $mysqlArgs = @('--no-defaults', '--no-monitor', ('--basedir="' + $MySqlHome + '"'),
        ('--datadir="' + $dataPath + '"'), '--bind-address=127.0.0.1',
        '--port=3307', '--mysqlx=OFF', '--default-time-zone=+08:00', '--console')
    if (Test-Path $initFile) { $mysqlArgs += ('--init-file="' + $initFile + '"') }
    Start-Process -FilePath $mysql -ArgumentList $mysqlArgs -WindowStyle Hidden -RedirectStandardOutput "$runtimePath/mysql.log" -RedirectStandardError "$runtimePath/mysql-error.log"
}
if (!$redisRunning) {
    $redis = Join-Path $RedisHome 'redis-server.exe'
    New-Item -ItemType Directory -Force -Path $redisData | Out-Null
    $redisArgs = @('--bind','127.0.0.1','--protected-mode','yes','--port','6379','--dir',
        ('"' + $redisData + '"'),'--appendonly','yes')
    Start-Process -FilePath $redis -ArgumentList $redisArgs -WindowStyle Hidden -RedirectStandardOutput "$runtimePath/redis.log" -RedirectStandardError "$runtimePath/redis-error.log"
}
$ready = $false
for ($attempt = 0; $attempt -lt 40; $attempt++) {
    if ((Find-Server 3307 'mysqld.exe' $dataPath) -and (Find-Server 6379 'redis-server.exe' $redisData)) {
        $ready = $true
        break
    }
    Start-Sleep -Seconds 1
}
if (!$ready) { throw "MySQL or Redis did not become ready. Check logs in $runtimePath" }

$previous = @{
    LAB_DB_URL=$env:LAB_DB_URL; LAB_DB_USER=$env:LAB_DB_USER; LAB_DB_PASSWORD=$env:LAB_DB_PASSWORD
    LAB_REDIS_HOST=$env:LAB_REDIS_HOST; LAB_REDIS_PORT=$env:LAB_REDIS_PORT; LAB_PORT=$env:LAB_PORT
}
$env:LAB_DB_URL = 'jdbc:mysql://127.0.0.1:3307/labdesk?connectionTimeZone=Asia/Shanghai'
$env:LAB_DB_USER = 'labdesk'
$env:LAB_DB_PASSWORD = $appPassword
$env:LAB_REDIS_HOST = '127.0.0.1'
$env:LAB_REDIS_PORT = '6379'
$env:LAB_PORT = "$Port"
try {
    $javaArgs = @('-Xmx512m', '-jar', ('"' + $jar + '"'))
    $app = Start-Process -FilePath (Get-Command java).Source -ArgumentList $javaArgs -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru -RedirectStandardOutput "$runtimePath/app-$Port.log" -RedirectStandardError "$runtimePath/app-error-$Port.log"
} finally {
    foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process') }
}
for ($attempt = 0; $attempt -lt 60; $attempt++) {
    if ($app.HasExited) { break }
    if (Test-Http $Port) {
        if (Test-Path $initFile) { Remove-Item -LiteralPath $initFile }
        Write-Output "LabDesk http://127.0.0.1:$Port/"
        exit 0
    }
    Start-Sleep -Seconds 1
}
throw "LabDesk did not become ready. Check $runtimePath/app-$Port.log"
