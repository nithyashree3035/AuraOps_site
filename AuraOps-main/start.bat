@echo off
echo [*] Stopping leftover processes...
taskkill /F /IM node.exe >nul 2>&1
taskkill /F /IM java.exe >nul 2>&1

echo.
echo [*] Checking Java...
java -version >nul 2>&1
if %errorlevel% neq 0 (
    echo [!] Java is not installed. Skipping Backend.
    echo [!] Starting Frontend only...
    cd frontend
    start "AuraOps-Frontend" cmd /c "npm run dev"
    echo [✓] Frontend running in a new window!
) else (
    echo [✓] Java found. Starting both...
    start "AuraOps-Backend" cmd /c "mvnw.cmd spring-boot:run"
    cd frontend
    start "AuraOps-Frontend" cmd /c "npm run dev"
    echo [✓] Backend and Frontend running in new windows!
)
echo.
pause
