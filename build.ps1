$ErrorActionPreference = 'Stop'
& mvn -B -ntp -f (Join-Path $PSScriptRoot 'pom.xml') verify
exit $LASTEXITCODE
