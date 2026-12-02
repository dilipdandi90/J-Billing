@echo off
REM Starts the J-Billing Spring Boot backend on http://localhost:8080
REM Uses JAVA_HOME if set, otherwise falls back to the JDK 21 installed by IntelliJ.
if "%JAVA_HOME%"=="" set "JAVA_HOME=%USERPROFILE%\.jdks\ms-21.0.8"
if not exist "%JAVA_HOME%\bin\java.exe" (
  echo Java not found. Install JDK 17+ and set JAVA_HOME.
  pause
  exit /b 1
)
cd /d "%~dp0"
call mvnw.cmd spring-boot:run
pause
