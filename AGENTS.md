# Repository notes

Android port of https://github.com/ryzendew/XBLA-Extract (Python + PyQt6). The Python originals
are kept in `reference/` and are the behavioural reference for the Java port.

## Build

```bash
export ANDROID_HOME=/opt/android-sdk   # needs platforms;android-35 + build-tools;35.0.0
./build.sh                             # -> dist/XBLA-Extract.apk
```

No Gradle: `build.sh` drives aapt2, javac, d8, zipalign and apksigner directly. Compile the sources
with `--release 17` (d8 in build-tools 35 rejects newer class files) and keep the code free of
`java.util.stream`, `List.of` and other APIs above minSdk 24 — verify by compiling against
`platforms/android-24/android.jar`.

## Tests

```bash
./tools/verify.sh    # Java core vs Python reference on generated fixtures (must stay all-PASS)
./tools/test-ui.sh   # Robolectric: activity layout, SAF sink/source, full UI flow
```

`tools/verify.sh` regenerates fixtures with `tools/make_fixtures.py`, so a change to the parsers has
to keep both implementations in agreement.

The Robolectric project lives in `tools/uismoke` and points its `sourceDirectory` at `app/src`. It
needs `--add-opens java.base/java.io=ALL-UNNAMED` (already in the pom) and the androidx.test AARs
unpacked into `tools/uismoke/libs` because Maven cannot put AARs on the test classpath.

## Copy

All user-visible text is in `app/src/dev/xbla/extract/ui/UiText.java` (plus `app_name` in
`res/values/strings.xml`). Never inline a literal in `MainActivity`; tests assert against the
`UiText` constants, so wording changes must not break the build.

- `tools/ui_text.py` reads/writes those two files (`--json`, `--apply FILE`).
- `tools/make_editor.py` regenerates `docs/editor.html` from them — run it after any copy change,
  it fails loudly if a key in its group table no longer exists.
- `tools/editor_server.py` serves `docs/` and accepts `POST /api/strings`, saving submissions to
  `tools/string-edits/` (git-ignored).

## Gotchas found the hard way

- In an STFS file the path indicator at `0xC032` sits inside the first file-table slot, so a
  synthetic package has to put `0xFFFF` in slot 0's parent field and the table-block count in slot
  0's start-cluster field.
- `DocumentsProvider` only implements the Bundle-based `query(...)`; the deprecated five-argument
  `ContentResolver.query` throws `UnsupportedOperationException` there, so `MainActivity.displayName`
  uses the Bundle form on API 26+.
- `DocumentsProvider` refuses to attach in tests unless the `ProviderInfo` is exported, grants URI
  permissions and is protected by `MANAGE_DOCUMENTS`.
- `javac` needs `-encoding UTF-8` (already in `build.sh`): the copy uses `·` and `…`.
- Directories are only created for files that are actually written; that reproduces the desktop
  tool's "delete junk files and empty folders" pass without needing to list or delete anything.
