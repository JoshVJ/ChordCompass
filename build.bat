@echo off
rem Builds a standalone Windows app (no Java needed to run it): dist\Chord Compass\Chord Compass.exe
rem Needs a full JDK 17+ whose "bin" folder is on PATH (javac, jar and jpackage).
cd /d "%~dp0"

where javac >nul 2>nul || (echo ERROR: javac not found. Install a JDK 17+ and add its bin folder to PATH. & goto :end)
where jar >nul 2>nul || (echo ERROR: jar not found. Add your JDK's bin folder to PATH. & goto :end)
where jpackage >nul 2>nul || (echo ERROR: jpackage not found. Add your JDK's bin folder to PATH. & goto :end)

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

:end
pause
