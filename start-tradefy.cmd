@echo off
setlocal
cd /d "%~dp0"
if not defined JAVA_HOME if exist "C:\Program Files\Java\jdk-17\bin\java.exe" set "JAVA_HOME=C:\Program Files\Java\jdk-17"
echo Starting the Tradefy trading page and API with the local simulation database.
echo Once Spring Boot starts, open http://localhost:8082/trading.html
call mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
if errorlevel 1 (
  echo Tradefy could not start. See the Maven error above.
  pause
  exit /b 1
)
