@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

echo ============================================================
echo   SURAKSHA-X - Offline Plug-and-Play Launcher
echo ============================================================

:: 1. Check Java
java -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java is not installed or not on PATH. Install Java 21 JDK.
    pause
    exit /b 1
)

:: 2. Check Maven
call mvn -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Apache Maven is not installed or not on PATH.
    pause
    exit /b 1
)

:: 3. One-time local .env setup for MySQL (avoids re-entering DB credentials)
if exist ".env" (
    for /f "usebackq tokens=1,* delims==" %%A in (".env") do (
        set "line=%%A"
        if not "!line!"=="" if not "!line:~0,1!"=="#" (
            set "%%A=%%B"
        )
    )
) else (
    echo [SETUP] First-time local MySQL configuration (.env not found).
    set /p INPUT_DB_USER="Enter MySQL username [default: root]: "
    if "!INPUT_DB_USER!"=="" set "INPUT_DB_USER=root"
    set /p INPUT_DB_PASS="Enter MySQL password (saved locally in .env, gitignored): "
    (
        echo DB_URL=jdbc:mysql://localhost:3306/suraksha_x?createDatabaseIfNotExist=true^&useSSL=false^&allowPublicKeyRetrieval=true^&serverTimezone=UTC
        echo DB_USERNAME=!INPUT_DB_USER!
        echo DB_PASSWORD=!INPUT_DB_PASS!
    ) > .env
    set "DB_URL=jdbc:mysql://localhost:3306/suraksha_x?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC"
    set "DB_USERNAME=!INPUT_DB_USER!"
    set "DB_PASSWORD=!INPUT_DB_PASS!"
    echo [SETUP] Saved local credentials to .env.
)

:: 3b. Dashboard login used by the backend, JavaFX client and web dashboard.
if "!SURAKSHA_DASHBOARD_USER!"=="" (
    set /p INPUT_DASH_USER="Dashboard username [default: dashboard]: "
    if "!INPUT_DASH_USER!"=="" set "INPUT_DASH_USER=dashboard"
    set "SURAKSHA_DASHBOARD_USER=!INPUT_DASH_USER!"
    powershell -NoProfile -Command "[IO.File]::AppendAllText('.env', 'SURAKSHA_DASHBOARD_USER=' + $env:SURAKSHA_DASHBOARD_USER + [Environment]::NewLine)"
)
if "!SURAKSHA_DASHBOARD_PASSWORD!"=="" (
    set /p INPUT_DASH_PASS="Dashboard password (saved locally in .env, gitignored): "
    if "!INPUT_DASH_PASS!"=="" (
        echo [ERROR] Dashboard password cannot be empty.
        pause
        exit /b 1
    )
    set "SURAKSHA_DASHBOARD_PASSWORD=!INPUT_DASH_PASS!"
    powershell -NoProfile -Command "[IO.File]::AppendAllText('.env', 'SURAKSHA_DASHBOARD_PASSWORD=' + $env:SURAKSHA_DASHBOARD_PASSWORD + [Environment]::NewLine)"
)
powershell -NoProfile -Command "if($env:SURAKSHA_DASHBOARD_PASSWORD.Length -lt 12 -or $env:SURAKSHA_DASHBOARD_PASSWORD -match '(?i)^(change_me|changeme|paste_|replace_)' -or $env:SURAKSHA_DASHBOARD_PASSWORD -match '(?i)placeholder'){ exit 1 }"
if errorlevel 1 (
    echo [ERROR] Dashboard password must be at least 12 characters and must not be a placeholder.
    pause
    exit /b 1
)

:: 4. Check MySQL Service
sc query MySQL80 | findstr "RUNNING" >nul 2>&1
if errorlevel 1 (
    echo [INFO] MySQL80 is not running. Attempting to start MySQL80...
    net start MySQL80 >nul 2>&1
    sc query MySQL80 | findstr "RUNNING" >nul 2>&1
    if errorlevel 1 (
        echo [WARN] Could not start MySQL80 automatically. Ensure MySQL is running on port 3306.
    ) else (
        echo [OK] MySQL80 started.
    )
) else (
    echo [OK] MySQL80 is running.
)

:: 5. Start Spring Boot Backend if not already listening on 8080
netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul 2>&1
if errorlevel 1 (
    echo [INFO] Starting SURAKSHA-X Backend on port 8080...
    start "SURAKSHA-X Backend" cmd /k "cd /d %~dp0 && mvn -pl suraksha-backend spring-boot:run"
) else (
    echo [OK] SURAKSHA-X Backend is already running on port 8080.
)

:: 6. Wait for backend readiness
echo [INFO] Waiting for backend health endpoint...
powershell -NoProfile -Command ^
  "$ready=$false; for($i=0;$i -lt 45;$i++){ try { $r=Invoke-RestMethod -Uri 'http://localhost:8080/actuator/health' -TimeoutSec 2; if($r.status -eq 'UP'){ $ready=$true; break } } catch {}; Start-Sleep -Seconds 2 }; if(-not $ready){ exit 1 }"
if errorlevel 1 (
    echo [ERROR] Backend did not become ready in time. Check the SURAKSHA-X Backend window.
    pause
    exit /b 1
)
echo [OK] Backend is ready.

:: 7. Check ESP32 COM port status
powershell -NoProfile -Command ^
  "$pair=($env:SURAKSHA_DASHBOARD_USER + ':' + $env:SURAKSHA_DASHBOARD_PASSWORD); $auth='Basic ' + [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($pair)); try { $ports=Invoke-RestMethod -Uri 'http://localhost:8080/api/v1/serial/ports' -Headers @{Authorization=$auth} -TimeoutSec 3; if($ports.Count -gt 0){ Write-Host '[OK] Detected Serial Ports:' ($ports.systemPortName -join ', ') } else { Write-Host '[WARN] No USB Serial COM ports detected. Connect ESP32 via USB or use Simulation Mode.' } } catch {}"

:: 8. Launch JavaFX Dashboard
echo [INFO] Launching SURAKSHA-X JavaFX Dashboard...
call mvn -pl suraksha-dashboard javafx:run

endlocal
