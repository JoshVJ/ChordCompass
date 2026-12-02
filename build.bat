@echo off
setlocal enabledelayedexpansion
rem Builds a standalone Windows app: dist\Chord Compass\Chord Compass.exe
rem Finds a full JDK 17+ automatically, so you do not need to edit PATH.
rem Any PATH change here only lasts while this script runs.
cd /d "%~dp0"

set "FOUND="

rem 1. Are the JDK tools already on PATH?
where javac >nul 2>nul && where jar >nul 2>nul && where jpackage >nul 2>nul && goto :havejdk

rem 2. JAVA_HOME
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\jpackage.exe" set "FOUND=%JAVA_HOME%"
if defined FOUND goto :usefound

rem 3. Common install folders. The last match wins, which is normally the newest.
for %%R in ("%ProgramFiles%\Java" "%ProgramFiles%\Eclipse Adoptium" "%ProgramFiles%\Microsoft" "%ProgramFiles%\Amazon Corretto" "%ProgramFiles%\Zulu" "%ProgramFiles%\BellSoft") do (
  if exist "%%~R\" for /d %%D in ("%%~R\*") do (
    if exist "%%D\bin\jpackage.exe" set "FOUND=%%D"
  )
)
if not defined FOUND goto :nojdk

:usefound
echo Using JDK at: %FOUND%
set "PATH=%FOUND%\bin;%PATH%"

:havejdk
if exist build rmdir /s /q build
if exist dist rmdir /s /q dist
mkdir build\classes build\jar dist

echo Compiling...
javac -d build\classes src\ChordCompass.java || (echo ERROR: compile failed & goto :end)
echo Creating jar...
jar --create --file build\jar\ChordCompass.jar --main-class ChordCompass -C build\classes . || (echo ERROR: jar failed & goto :end)
echo Packaging app...
jpackage --type app-image --name "Chord Compass" --app-version 1.0 --input build\jar --main-jar ChordCompass.jar --main-class ChordCompass --dest dist || (echo ERROR: jpackage failed & goto :end)

echo.
echo Done: dist\Chord Compass\Chord Compass.exe
goto :end

:nojdk
echo ERROR: Could not find a full JDK 17 or newer with jar and jpackage.
echo Install one, for example Eclipse Temurin, then run this again.
echo If it is installed somewhere unusual, set JAVA_HOME to its folder first:
echo    set "JAVA_HOME=C:\path\to\your\jdk"

:end
pause
