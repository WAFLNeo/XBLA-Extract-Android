XBLA Extract for Android
=========================

An Android app that turns Xbox 360 STFS packages (LIVE / PIRS / CON) and Xbox disc images
(XGD1 / XGD2 / XGD3 / original Xbox ISO) into a normal folder, written straight into any folder
you pick on the phone — internal storage, an SD card, a USB drive or a cloud provider.

**[Download the APK](https://github.com/WAFLNeo/XBLA-Extract-Android/releases/download/v1.0/XBLA-Extract.apk)**
— 62 KB, Android 7.0+, no permissions, no network access. The same file is committed at
[`dist/XBLA-Extract.apk`](dist/XBLA-Extract.apk).

Wording not to your taste? [`docs/editor.html`](docs/editor.html) is a form that edits every string
the app shows, with a live preview, and sends the result back.

Install
-------

1. Copy `dist/XBLA-Extract.apk` to the phone (USB, Google Drive, `adb push`, ...).
2. Tap it and allow "install unknown apps" for the file manager you opened it with.
   Or over USB: `adb install -r dist/XBLA-Extract.apk`

Using it
--------

1. **Choose file** — pick the game package. STFS packages often have no extension, so the picker
   shows all files. The app reads the package and shows its type, the game title (from
   `ArcadeInfo.xml`), the file count and the total size.
2. **Choose folder** — pick any folder with the system folder picker. The grant is persisted, so the
   app can keep writing there in later sessions.
3. **Sub-folder name** — pre-filled with the game title. Clear it to extract straight into the
   folder you picked instead of a new sub-folder.
4. **Extract to folder** — a progress bar shows the current file, and the result line says how many
   files were written, how big they were and where they went.

`View contents` lists every file and folder inside the package before you extract.

Changing the wording
-------------------

Every string the screen shows lives in
[`app/src/dev/xbla/extract/ui/UiText.java`](app/src/dev/xbla/extract/ui/UiText.java), and the launcher
name is `app_name` in `app/res/values/strings.xml`. Edit either file and rebuild — nothing else
hard-codes copy.

There is also a form for it: [`docs/editor.html`](docs/editor.html) lists every string with a live
phone preview, and its *Send changes* button posts the edits to `tools/editor_server.py`, which drops
them in `tools/string-edits/`. Apply one and rebuild:

```bash
python3 tools/editor_server.py --port 12000          # serves docs/ + POST /api/strings
python3 tools/ui_text.py --apply tools/string-edits/edit-YYYYmmdd-HHMMSS.json
python3 tools/make_editor.py                          # regenerate the form after copy changes
./build.sh
```

Options
-------

`Skip junk files (Thumbs.db, .DS_Store) and empty folders` is on by default and matches what the
desktop tool does after extracting: junk files are never written and folders that would end up empty
are never created.

What it does not do
-------------------

This is the extraction half of [XBLA-Extract](https://github.com/ryzendew/XBLA-Extract): it reads
STFS packages and ISOs and writes folders. It does not create packages or ISOs, and it does not
modify files.

Notes and limits
----------------

- Files are streamed, so multi-gigabyte packages work; nothing is loaded into memory.
- Nothing leaves the phone. The app declares no permissions at all — all file access goes through
  the Storage Access Framework pickers.
- Some cloud providers hand out a stream instead of a seekable file. The app then copies the package
  into its own cache first (the progress line says so), which needs that much free space.
- Re-extracting into the same folder overwrites the existing files instead of creating `name (1)`
  duplicates.
- Android 11+ blocks the folder picker from choosing `Android/data` and `Android/obb`; every other
  folder is fine.

Building from source
--------------------

Needs a JDK 17+ and the Android SDK with build-tools 35 and platform 35:

```bash
export ANDROID_HOME=/opt/android-sdk     # sdkmanager "platforms;android-35" "build-tools;35.0.0"
./build.sh                               # writes dist/XBLA-Extract.apk
```

`build.sh` runs `aapt2 compile/link`, `javac`, `d8`, `zipalign` and `apksigner` directly, so no
Gradle download is needed. The signing key is generated once into `build/` and reused; it is a
self-signed key, which is normal for sideloaded apps.

Repository layout
-----------------

```
app/src/dev/xbla/extract/core/   format parsing and extraction (plain Java, no Android APIs)
app/src/dev/xbla/extract/ui/     activity, SAF document source and sink
app/res/                         theme, strings, launcher icons
reference/                       the original Python tool this port is based on (MIT)
tools/verify.sh                  compares the Java core against the Python reference
tools/test-ui.sh                 Robolectric tests: activity, SAF sink/source, full UI flow
tools/make_fixtures.py           builds the synthetic STFS packages and ISO used by the tests
```

Testing
-------

The extraction engine is checked byte-for-byte against the original Python implementation, and the
Android layer is exercised on the JVM with Robolectric against a real `DocumentsProvider`:

```bash
./tools/verify.sh     # Java core vs Python reference: CON, LIVE, ISO, cluster math, game names
./tools/test-ui.sh    # Activity layout, SAF writes/reads, full "pick file -> pick folder -> extract"
```

Credits and licence
-------------------

MIT, same as the original project: `reference/` holds the Python sources of
[ryzendew/XBLA-Extract](https://github.com/ryzendew/XBLA-Extract) (MIT, Copyright (c) 2022 Corey
Clark), whose `stfs_extract.py` and `xiso.py` define the behaviour this port reproduces.
