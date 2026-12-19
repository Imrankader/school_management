$scriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $scriptDir) { $scriptDir = "c:\Users\Abdul Kader\Downloads\School management\School management" }
$backendDir = Join-Path $scriptDir "school-management"
$frontendDir = Join-Path $scriptDir "school-frontend"
$mavenCmd = Join-Path $backendDir "apache-maven-3.9.6\bin\mvn.cmd"
if (-not (Test-Path $mavenCmd)) { $mavenCmd = "mvn" }

# The backend is ONE Spring Boot application (modular monolith): build it, then run the single jar on :8080.
# Needs DB_PASSWORD and JWT_SECRET in the environment (see school-management/README.md).
Write-Host "Building the backend..." -ForegroundColor Cyan
Push-Location $backendDir
& $mavenCmd -q -DskipTests -pl school-app -am package
Pop-Location

Write-Host "Starting School App (all modules) on :8080..." -ForegroundColor Cyan
$jar = Join-Path $backendDir "school-app\target\school-app-1.0.0-SNAPSHOT.jar"
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$Host.UI.RawUI.WindowTitle = 'School App [8080]'; java -jar '$jar'"

Write-Host "Starting React Frontend..." -ForegroundColor Green
Start-Process powershell -ArgumentList "-NoExit", "-Command", "`$Host.UI.RawUI.WindowTitle = 'React Frontend [5173]'; cd '$frontendDir'; npm run dev"

Write-Host "Started! You can close these windows manually or run .\stop_all.ps1 when you want to stop the application." -ForegroundColor Yellow
