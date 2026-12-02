#!/usr/bin/env bash
# Builds a standalone app (no Java needed to run it) for the OS you run this on.
#   macOS  -> dist/Chord Compass.app
#   Linux  -> dist/Chord Compass/
# Requires a JDK 17 or newer (javac, jar, jpackage on your PATH).
set -euo pipefail
cd "$(dirname "$0")"
rm -rf build dist
mkdir -p build/classes build/jar dist
javac -d build/classes src/ChordCompass.java
jar --create --file build/jar/ChordCompass.jar --main-class ChordCompass -C build/classes .
jpackage --type app-image \
  --name "Chord Compass" \
  --app-version 1.0 \
  --input build/jar \
  --main-jar ChordCompass.jar \
  --main-class ChordCompass \
  --dest dist
echo "Done. Look in the dist folder."
