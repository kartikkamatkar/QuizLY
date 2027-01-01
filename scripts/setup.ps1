# QuizLY Local Bootstrap Script (Windows PowerShell)
# Creates .env files with secure random secrets and prepares config-repo.

$ErrorActionPreference = "Stop"

function New-RandomHex {
    param([int]$Bytes = 32)
    $buffer = New-Object byte[] $Bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Fill($buffer)
    return ([System.BitConverter]::ToString($buffer) -replace "-", "").ToLower()
}

if (-not (Test-Path ".env")) {
    $jwt = New-RandomHex -Bytes 32
    $dbPass = New-RandomHex -Bytes 16
    $grafanaPass = New-RandomHex -Bytes 12

    $content = Get-Content ".env.example" -Raw
    $content = $content -replace "replace-with-random-secret-at-least-32-characters", $jwt
    $content = $content -replace "replace-with-strong-db-password", $dbPass
    $content = $content -replace "replace-with-strong-grafana-password", $grafanaPass
    Set-Content -Path ".env" -Value $content -Encoding UTF8
    Write-Host "Created .env with generated secrets (DB_PASSWORD, JWT_SECRET, GRAFANA_ADMIN_PASSWORD)." -ForegroundColor Green
} else {
    Write-Host ".env already exists. Leaving it unchanged." -ForegroundColor Yellow
}

if (-not (Test-Path "quizly-frontend\.env")) {
    Copy-Item "quizly-frontend\.env.example" "quizly-frontend\.env"
    Write-Host "Created quizly-frontend\.env from example." -ForegroundColor Green
} else {
    Write-Host "quizly-frontend\.env already exists. Leaving it unchanged." -ForegroundColor Yellow
}

if (Test-Path "config-repo") {
    if (-not (Test-Path "config-repo\.git")) {
        git -C config-repo init
        git -C config-repo add -A
        git -C config-repo commit -m "Initialize QuizLY config-repo"
        Write-Host "Initialized local git repository inside config-repo." -ForegroundColor Green
    } else {
        Write-Host "config-repo is already initialized as a git repository." -ForegroundColor Yellow
    }
}

Write-Host "`nBootstrap complete! Next steps:" -ForegroundColor Cyan
Write-Host "  1. (Optional) Add MAIL_USERNAME, MAIL_PASSWORD, and OPENAI_API_KEY in .env"
Write-Host "  2. Run full stack: docker compose up --build -d"
Write-Host "  3. Open frontend:  http://localhost:3001 (Docker) or http://localhost:5173 (npm run dev)"
