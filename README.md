# Chord Compass
Built with Claude (Anthropic)

An interactive circle of fifths. Pick a key, see its chords, browse common
progressions, and hear them played with a piano or chiptune sound.

![light theme](docs/preview-light.png)
![dark theme](docs/preview-dark.png)

## How to use it

* **Drag** the highlighted window around the circle (or press the left/right arrow keys) to change key.
* **Click the outer ring** for a major key, **the middle ring** for a minor key
  (or use the Major / Minor switch at the top right).
* **Click any chord card** to hear that chord.
* **Click a progression** to see it written out in your key, then press **Play Sample**.
* Switch between **Piano** and **Chiptune**, change the **tempo**, or turn on **Loop**.
* Along the bottom, choose **Light** or **Dark** and one of six **accent colours**.
  Your choice is remembered the next time you open the app.

## Run it right now (needs a JDK 17+)

    java src/ChordCompass.java

## Make a double-clickable app

The app is one Java file with no libraries. `jpackage` (included with the JDK)
bundles it together with its own Java runtime, so people who run the result
do not need Java installed. jpackage can only build for the OS it is running on.

| OS      | Command     | Result                                    |
|---------|-------------|-------------------------------------------|
| Windows | `build.bat` | `dist\Chord Compass\Chord Compass.exe`    |
| macOS   | `./build.sh`| `dist/Chord Compass.app`                  |

Don't have both machines? Push this folder to a GitHub repository, open the
**Actions** tab, and run **Build desktop apps**. It builds on Windows and macOS
and attaches a zip for each.

Notes:

* macOS builds are not code-signed, so the first launch needs
  right-click -> Open. A build made on an Apple Silicon Mac/runner runs on
  Apple Silicon; build on an Intel Mac for Intel.
* On Windows, if `build.bat` says `jar` or `jpackage` is not found, your JDK's `bin`
  folder is not on PATH (the Oracle installer only adds a few shortcuts). Add it, e.g.
  `set "PATH=C:\Program Files\Java\jdk-27.0.1.1\bin;%PATH%"`.
* To add your own icon, add `--icon path/to/icon.ico` (Windows) or
  `--icon path/to/icon.icns` (macOS) to the jpackage line.

## How the sound works

There are no audio files. `Synth` builds each progression as raw samples:
the piano is additive synthesis (decaying harmonics, slight string
inharmonicity, a hammer-thump noise burst); the chiptune is a 25% pulse-wave
arpeggio over a triangle-wave bass with noise hi-hats. The result streams to
the sound card through `javax.sound.sampled`. Chords use smooth voice leading
so each one moves as little as possible from the last.
