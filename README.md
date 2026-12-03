# Chord Compass

Built with Claude (Anthropic)

An interactive circle of fifths. Pick a key, see its chords, browse common
progressions, and hear them played with a piano or chiptune sound.

## How to use it

* **Drag** the highlighted window around the circle (or press the left/right arrow keys) to change key.
<img width="1315" height="748" alt="image" src="https://github.com/user-attachments/assets/92cb486b-87d0-4633-a89d-633a30270579" />
<br><br><br>

* **Click a progression** to see it written out in your key, then press **Play Sample**.
<img width="1312" height="742" alt="image" src="https://github.com/user-attachments/assets/c5324fa6-7214-4024-8091-add0cbf3c826" />
<img width="1316" height="743" alt="image" src="https://github.com/user-attachments/assets/1539f751-e8a5-4b98-955f-756e19e23ea9" />
<br><br><br>

* **Click any chord card** to hear that chord.
<img width="1316" height="746" alt="image" src="https://github.com/user-attachments/assets/10b678b9-d3cc-48f1-bb7e-c57a3006fc3a" />
<br><br><br>

* **Click the outer ring** for a major key, **the middle ring** for a minor key
  (or use the Major / Minor switch at the top right).
<img width="1313" height="744" alt="image" src="https://github.com/user-attachments/assets/d4ebf2a7-17ce-42f7-9753-b4f9b3dbe668" />
<img width="1313" height="741" alt="image" src="https://github.com/user-attachments/assets/549ff4cb-71a1-4cad-b3ab-7b05a658a15b" />
<br><br><br>

* **Build your own:** the row under "How to play" is your progression. Drag any chord from
  "Chords in this key" onto a slot to replace it, drag one slot onto another to swap them,
  or drop a chord on the dashed **+** slot to add one (up to 7). Hover a slot and click the **x**
  to remove it, or press **Reset** to go back to the preset. Your edits follow you when you
  rotate the circle to another key, and play back with **Play Sample**.
<img width="1318" height="747" alt="image" src="https://github.com/user-attachments/assets/5a9d31b8-6cfe-40f6-992d-35980343d3ef" />
<br><br><br>

* Switch between **Piano** and **Chiptune**, change the **tempo**, or turn on **Loop**.
* Along the bottom, choose **Light** or **Dark** and one of six **accent colours**.
  Your choice is remembered.

## Download

Go to the **[Releases](https://github.com/JoshVJ/ChordCompass/releases/latest)** page and download the file for your computer:

| Computer | File |
|----------|------|
| Windows | `ChordCompass-Windows-Setup.exe` |
| Mac with Apple chip (M1 or newer) | `ChordCompass-macOS-AppleSilicon.dmg` |
| Mac with Intel chip | `ChordCompass-macOS-Intel.dmg` |

You do not need to install Java; it is bundled.

**Windows:** run the setup file. Because the app is not code-signed, Windows SmartScreen may
say "Windows protected your PC". Click **More info**, then **Run anyway**.

**Mac:** open the `.dmg` and drag *Chord Compass* into Applications. The first time, macOS
will refuse to open it because it is not notarized. Right-click (or Control-click) the app,
choose **Open**, then **Open** again. If you still see a block, go to
*System Settings > Privacy & Security* and click **Open Anyway**.

Not sure which Mac you have? Apple menu > About This Mac. "Chip: Apple M..." means Apple Silicon.

---

# For developers

## Run from source (needs a JDK 17+)

    java src/ChordCompass.java

## Publish a release (installers built automatically)

1. Push this folder to a GitHub repository.
2. Tag a version and push the tag:

       git tag v1.0.0
       git push origin v1.0.0

3. Open the **Actions** tab and watch **Build installers** run (a few minutes).
   When it finishes, the installers appear on the repository's **Releases** page.

Use plain version numbers like `v1.0.0` or `v1.2.3` (the installers require
numbers only). You can also run the workflow by hand from the Actions tab to
test it; that builds the installers as downloadable artifacts without publishing.

The workflow builds on GitHub's own Windows and macOS machines, because
jpackage can only build for the OS it runs on. The Intel Mac build is marked
optional: if GitHub renames or retires that runner, the other builds still
succeed, and you can delete that entry from `.github/workflows/build.yml`.

Before sharing publicly, consider adding a `LICENSE` file (for example MIT);
without one, others have no permission to reuse the code.

## Build locally

These make a plain app folder (not an installer) for your own OS:

| OS      | Command      | Result                                  |
|---------|--------------|-----------------------------------------|
| Windows | `build.bat`  | `dist\Chord Compass\Chord Compass.exe`  |
| macOS   | `./build.sh` | `dist/Chord Compass.app`                |

`build.bat` finds your JDK automatically (PATH, then `JAVA_HOME`, then the
usual folders under `C:\Program Files`). If your JDK is somewhere unusual, run
`set "JAVA_HOME=C:\path\to\jdk"` first.

## How the sound works

There are no audio files. `Synth` builds each progression as raw samples:
the piano is additive synthesis (decaying harmonics, slight string
inharmonicity, a hammer-thump noise burst); the chiptune is a 25% pulse-wave
arpeggio over a triangle-wave bass with noise hi-hats. The result streams to
the sound card through `javax.sound.sampled`. Chords use smooth voice leading
so each one moves as little as possible from the last.

## Changing the icon

`packaging/icon.png` is drawn by `ChordCompass.makeIcon`. To use your own,
replace `icon.ico` (Windows) and `icon.icns` (macOS) in `packaging/`.
