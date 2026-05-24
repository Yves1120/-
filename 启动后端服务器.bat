@echo off
echo ========================================
echo   AI Interview Coach - Backend Server
echo ========================================
echo.

REM Set Java 17 as JAVA_HOME
set JAVA_HOME=C:\Program Files\Java\jdk-17.0.19
set PATH=%JAVA_HOME%\bin;%PATH%

echo Using Java: %JAVA_HOME%
echo.

REM Check Java version
java -version

echo.
echo Starting Spring Boot application...
echo.

REM Navigate to backend directory
cd /d "%~dp0backend"

REM Clean and run
call mvn clean spring-boot:run

pause
