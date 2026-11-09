$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath (Join-Path $PSScriptRoot 'backend')
if (-not (Test-Path -LiteralPath '.env')) { throw 'Copy .env.example to .env and configure the production database, HTTPS origin, and administrator first.' }
& java -jar platform.jar --spring.profiles.active=prod,mysql
exit $LASTEXITCODE
