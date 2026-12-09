# Starts the Tradefy backend (Spring Boot, port 8082) after loading ".env".
# Usage (from the repository root):  .\scripts\run-backend.ps1
# Optional: .\scripts\run-backend.ps1 -SpringProfile local   (H2 file database, no MySQL needed)
param([string]$SpringProfile = "")

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$envFile = Join-Path $root ".env"
if (Test-Path $envFile) {
    foreach ($line in Get-Content $envFile) {
        $trimmed = $line.Trim()
        if ($trimmed -eq "" -or $trimmed.StartsWith("#")) { continue }
        $parts = $trimmed.Split("=", 2)
        if ($parts.Count -ne 2) { continue }
        $name = $parts[0].Trim()
        $value = $parts[1].Trim().Trim('"')
        # Empty values are skipped so that the defaults of application.properties apply.
        if ($value -ne "") { Set-Item -Path "Env:$name" -Value $value }
    }
    Write-Host "Loaded settings from .env"
} else {
    Write-Host "No .env file found: using the defaults of application.properties (see .env.example)."
}

$mvnArgs = @("spring-boot:run")
if ($SpringProfile -ne "") { $mvnArgs += "-Dspring-boot.run.profiles=$SpringProfile" }
& "$root\mvnw.cmd" @mvnArgs
