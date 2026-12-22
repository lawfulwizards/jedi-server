@echo off
setlocal
cd /d "%~dp0"
if not exist jedi.properties (
  echo no jedi.properties - copy jedi.properties.example
  exit /b 1
)
if not exist gradlew.bat (
  where gradle >nul 2>nul || (echo no gradle & exit /b 1)
  call gradle wrapper --gradle-version 8.9
)
call gradlew.bat shadowJar --console=plain -q
if errorlevel 1 exit /b 1
java -jar build\libs\jedi-server-all.jar
