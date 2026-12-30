package dev.xbla.extract.ui;

import java.util.Locale;

/**
 * Every user-visible string in the app. This file is the single source of truth for the wording;
 * the strings editor (docs/editor.html) is generated from it and edits are written back here.
 *
 * <p>Templates use {@code %1$s} / {@code %1$d} placeholders and are rendered with {@link #fmt}.
 */
public final class UiText {

    private UiText() {
    }

    // ---------------------------------------------------------------- header

    public static final String APP_TITLE = "XBLA Extract";
    public static final String APP_SUBTITLE =
            "Turn Xbox 360 packages and Xbox disc images into a normal folder you can move anywhere.";

    // -------------------------------------------------------- step 1: source

    public static final String STEP_SOURCE = "1  Choose the game";
    public static final String STEP_SOURCE_CAPTION =
            "An STFS package (LIVE / PIRS / CON) or an Xbox ISO image.";
    public static final String BUTTON_CHOOSE_FILE = "Choose file";
    public static final String STATUS_NO_SOURCE = "Nothing selected yet.";
    public static final String BUTTON_VIEW_CONTENTS = "View contents";
    public static final String STATUS_READING = "Reading %1$s…";
    public static final String STATUS_UNREADABLE = "This file could not be read.";
    public static final String KIND_STFS = "STFS package · %1$s";
    public static final String KIND_ISO = "Xbox ISO image";
    public static final String STATUS_FILE_COUNT = "%1$d files · %2$s";

    // -------------------------------------------------------- step 2: folder

    public static final String STEP_FOLDER = "2  Choose the folder";
    public static final String STEP_FOLDER_CAPTION =
            "Any folder works: internal storage, SD card, USB drive or cloud storage.";
    public static final String BUTTON_CHOOSE_FOLDER = "Choose folder";
    public static final String STATUS_NO_FOLDER = "No folder selected yet.";
    public static final String HINT_FOLDER_NAME = "Sub-folder name (leave empty to use the folder as-is)";
    public static final String LABEL_INTERNAL_STORAGE = "Internal storage";

    // --------------------------------------------------------------- options

    public static final String OPTION_SKIP_JUNK =
            "Skip junk files (Thumbs.db, .DS_Store) and empty folders";

    // --------------------------------------------------------------- actions

    public static final String BUTTON_EXTRACT = "Extract to folder";
    public static final String BUTTON_CANCEL = "Cancel";
    public static final String BUTTON_STOPPING = "Stopping…";
    public static final String FOOTER_NOTE =
            "Everything runs on your phone. Nothing is uploaded and no internet permission is used.";

    // -------------------------------------------------------------- progress

    public static final String PROGRESS_OPENING = "Opening package…";
    public static final String PROGRESS_COPYING = "Copying file into app cache (%1$s)…";
    public static final String PROGRESS_FILE = "%1$d / %2$d   %3$s";

    // ---------------------------------------------------------------- result

    public static final String RESULT_STOPPED = "Stopped after %1$d files.";
    public static final String RESULT_DONE = "Extracted %1$d files (%2$s) in %3$d s.";
    public static final String RESULT_FAILURES = "%1$d file(s) failed.";
    public static final String TOAST_STOPPED = "Extraction stopped";
    public static final String TOAST_FINISHED = "Extraction finished";

    // ---------------------------------------------------------------- dialogs

    public static final String DIALOG_CONTENTS_TITLE = "%1$d files · %2$s";
    public static final String DIALOG_CONTENTS_MORE = "… %1$d more";
    public static final String BUTTON_CLOSE = "Close";
    public static final String DIALOG_ERROR_TITLE = "Something went wrong";
    public static final String BUTTON_OK = "OK";
    public static final String ERROR_NO_FILE_PICKER = "No file picker is available on this device.";
    public static final String ERROR_NO_FOLDER_PICKER = "No folder picker is available on this device.";

    public static String fmt(String template, Object... args) {
        return String.format(Locale.US, template, args);
    }
}
