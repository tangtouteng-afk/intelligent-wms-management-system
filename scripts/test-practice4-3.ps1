param(
    [switch]$Integration,
    [switch]$Offline
)
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path -Parent $PSScriptRoot

$taskSettingsPath = Join-Path $taskRoot '.vscode/settings.json'
$taskSettings = $null
if (Test-Path -LiteralPath $taskSettingsPath) {
    $taskSettings = Get-Content -LiteralPath $taskSettingsPath -Raw | ConvertFrom-Json
}

$taskMaven = if ($taskSettings) { $taskSettings.'maven.executable.path' } else { $null }
if ([string]::IsNullOrWhiteSpace($taskMaven) -or -not (Test-Path -LiteralPath $taskMaven)) {
    $mvnCmd = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if (-not $mvnCmd) {
        $mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
    }
    if (-not $mvnCmd) {
        $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' + [Environment]::GetEnvironmentVariable('Path', 'User') + ';' + $env:Path
        $mvnCmd = Get-Command mvn.cmd -ErrorAction Stop
    }
    $taskMaven = $mvnCmd.Source
}

if ($taskSettings -and $taskSettings.'java.configuration.runtimes') {
    $taskJdk = $taskSettings.'java.configuration.runtimes' | Where-Object { $_.name -eq 'JavaSE-17' } | Select-Object -First 1
    if ($taskJdk -and (Test-Path -LiteralPath $taskJdk.path)) { $env:JAVA_HOME = $taskJdk.path }
}

$taskPreviousNeo4j = $env:WMS_NEO4J_TEST_PASSWORD
$taskPreviousMysql = $env:WMS_MYSQL_TEST_PASSWORD
try {
    if ($Integration) {
        $taskSecretPath = Join-Path $taskRoot 'pressure-wms-backend/src/main/resources/local-secrets.properties'
        if (-not (Test-Path -LiteralPath $taskSecretPath)) {
            throw "Integration tests require $taskSecretPath"
        }
        foreach ($taskLine in (Get-Content -LiteralPath $taskSecretPath)) {
            if ($taskLine -match '^\s*NEO4J_PASSWORD\s*=(.*)$') { $env:WMS_NEO4J_TEST_PASSWORD = $Matches[1].Trim() }
            if ($taskLine -match '^\s*WMS_DB_PASSWORD\s*=(.*)$') { $env:WMS_MYSQL_TEST_PASSWORD = $Matches[1].Trim() }
        }
        if (-not $env:WMS_NEO4J_TEST_PASSWORD -or -not $env:WMS_MYSQL_TEST_PASSWORD) {
            throw 'Integration tests require NEO4J_PASSWORD and WMS_DB_PASSWORD in local-secrets.properties.'
        }
    } else {
        $env:WMS_NEO4J_TEST_PASSWORD = $null
        $env:WMS_MYSQL_TEST_PASSWORD = $null
    }

    $mvnArgs = @('-f', (Join-Path $taskRoot 'pressure-wms-backend/pom.xml'))
    if ($Offline) { $mvnArgs += '-o' }
    $mvnArgs += 'test'

    & $taskMaven @mvnArgs
    if ($LASTEXITCODE -ne 0) { throw "Tests failed with exit code $LASTEXITCODE" }
} finally {
    $env:WMS_NEO4J_TEST_PASSWORD = $taskPreviousNeo4j
    $env:WMS_MYSQL_TEST_PASSWORD = $taskPreviousMysql
}
