package dev.xbla.extract.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import dev.xbla.extract.core.Extractor;
import dev.xbla.extract.core.Item;
import dev.xbla.extract.core.Names;
import dev.xbla.extract.core.RandomSource;
import dev.xbla.extract.core.Sink;
import dev.xbla.extract.core.StfsPackage;
import dev.xbla.extract.core.XisoImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {

    private static final int REQUEST_PICK_FILE = 11;
    private static final int REQUEST_PICK_FOLDER = 12;

    private static final int BG = 0xFF0E1116;
    private static final int CARD = 0xFF171C24;
    private static final int FIELD = 0xFF11161D;
    private static final int STROKE = 0xFF242C38;
    private static final int TEXT = 0xFFEDF1F7;
    private static final int MUTED = 0xFF8E9AAB;
    private static final int ACCENT = 0xFF107C10;
    private static final int ACCENT_PRESSED = 0xFF0C5E0C;
    private static final int BUTTON_IDLE = 0xFF212A36;
    private static final int BUTTON_PRESSED = 0xFF2A3543;
    private static final int BUTTON_DISABLED = 0xFF1A212A;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private Uri sourceUri;
    private Uri treeUri;
    private String sourceName = "";
    private List<Item> items = new ArrayList<>();
    private int fileCount;
    private long contentBytes;
    private volatile boolean cancelRequested;
    private boolean busy;

    private TextView sourceStatus;
    private TextView folderStatus;
    private TextView progressLabel;
    private TextView summary;
    private Button viewContentsButton;
    private Button extractButton;
    private Button cancelButton;
    private EditText folderName;
    private CheckBox skipJunk;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(0xFF0B0E13);
        getWindow().setNavigationBarColor(0xFF0B0E13);
        setContentView(buildLayout());
        updateReadyState();
    }

    @Override
    protected void onDestroy() {
        cancelRequested = true;
        worker.shutdownNow();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- layout

    private View buildLayout() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(28));
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = text("XBLA Extract", 27, TEXT, true);
        root.addView(title);
        TextView subtitle = text(
                "Turn Xbox 360 packages and Xbox disc images into a normal folder you can move anywhere.",
                13, MUTED, false);
        addWithMargin(root, subtitle, 6);

        LinearLayout sourceCard = card(root, 22);
        sourceCard.addView(stepLabel("1  Choose the game"));
        sourceCard.addView(caption(
                "An STFS package (LIVE / PIRS / CON) or an Xbox ISO image."));
        Button chooseFile = button("Choose file", true);
        chooseFile.setOnClickListener(v -> pickSource());
        addWithMargin(sourceCard, chooseFile, 14);

        sourceStatus = text("Nothing selected yet.", 13, MUTED, false);
        addWithMargin(sourceCard, sourceStatus, 12);

        viewContentsButton = button("View contents", false);
        viewContentsButton.setVisibility(View.GONE);
        viewContentsButton.setOnClickListener(v -> showContents());
        addWithMargin(sourceCard, viewContentsButton, 10);

        LinearLayout folderCard = card(root, 14);
        folderCard.addView(stepLabel("2  Choose the folder"));
        folderCard.addView(caption(
                "Any folder works: internal storage, SD card, USB drive or cloud storage."));
        Button chooseFolder = button("Choose folder", false);
        chooseFolder.setOnClickListener(v -> pickFolder());
        addWithMargin(folderCard, chooseFolder, 14);

        folderStatus = text("No folder selected yet.", 13, MUTED, false);
        addWithMargin(folderCard, folderStatus, 12);

        folderName = field("Sub-folder name (leave empty to use the folder as-is)");
        addWithMargin(folderCard, folderName, 12);

        LinearLayout optionsCard = card(root, 14);
        skipJunk = new CheckBox(this);
        skipJunk.setText("Skip junk files (Thumbs.db, .DS_Store) and empty folders");
        skipJunk.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        skipJunk.setTextColor(TEXT);
        skipJunk.setChecked(true);
        skipJunk.setButtonTintList(ColorStateList.valueOf(ACCENT));
        optionsCard.addView(skipJunk);

        extractButton = button("Extract to folder", true);
        extractButton.setOnClickListener(v -> startExtraction());
        addWithMargin(root, extractButton, 20);

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(ColorStateList.valueOf(ACCENT));
        progress.setVisibility(View.GONE);
        addWithMargin(root, progress, 18);

        progressLabel = text("", 13, TEXT, false);
        progressLabel.setVisibility(View.GONE);
        addWithMargin(root, progressLabel, 8);

        cancelButton = button("Cancel", false);
        cancelButton.setVisibility(View.GONE);
        cancelButton.setOnClickListener(v -> {
            cancelRequested = true;
            cancelButton.setEnabled(false);
            cancelButton.setText("Stopping…");
        });
        addWithMargin(root, cancelButton, 10);

        summary = text("", 13, MUTED, false);
        addWithMargin(root, summary, 14);

        TextView footer = text(
                "Everything runs on your phone. Nothing is uploaded and no internet permission is used.",
                12, 0xFF66707E, false);
        addWithMargin(root, footer, 26);

        return scroll;
    }

    private TextView stepLabel(String value) {
        return text(value, 17, TEXT, true);
    }

    private TextView caption(String value) {
        TextView view = text(value, 13, MUTED, false);
        view.setPadding(0, dp(4), 0, 0);
        return view;
    }

    private LinearLayout card(LinearLayout parent, int topMarginDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable background = rounded(CARD, 18);
        background.setStroke(dp(1), STROKE);
        card.setBackground(background);
        addWithMargin(parent, card, topMarginDp);
        return card;
    }

    private TextView text(CharSequence value, float sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT_BOLD);
        }
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    private Button button(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setTextColor(primary ? Color.WHITE : TEXT);
        button.setBackground(buttonBackground(primary));
        button.setStateListAnimator(null);
        button.setPadding(dp(18), dp(12), dp(18), dp(12));
        button.setMinimumHeight(0);
        button.setMinHeight(0);
        return button;
    }

    private Drawable buttonBackground(boolean primary) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed},
                rounded(primary ? ACCENT_PRESSED : BUTTON_PRESSED, 14));
        states.addState(new int[]{-android.R.attr.state_enabled}, rounded(BUTTON_DISABLED, 14));
        states.addState(new int[]{}, rounded(primary ? ACCENT : BUTTON_IDLE, 14));
        return states;
    }

    private EditText field(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        edit.setTextColor(TEXT);
        edit.setHintTextColor(MUTED);
        edit.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable background = rounded(FIELD, 12);
        background.setStroke(dp(1), STROKE);
        edit.setBackground(background);
        return edit;
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radiusDp));
        return drawable;
    }

    private void addWithMargin(LinearLayout parent, View child, int topMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(topMarginDp);
        parent.addView(child, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ------------------------------------------------------------ selection

    private void pickSource() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQUEST_PICK_FILE);
        } catch (ActivityNotFoundException e) {
            showError("No file picker is available on this device.");
        }
    }

    private void pickFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_PICK_FOLDER);
        } catch (ActivityNotFoundException e) {
            showError("No folder picker is available on this device.");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        if (requestCode == REQUEST_PICK_FILE) {
            try {
                getContentResolver().takePersistableUriPermission(
                        uri, data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // not all providers offer persistable grants
            }
            loadSource(uri);
        } else if (requestCode == REQUEST_PICK_FOLDER) {
            try {
                getContentResolver().takePersistableUriPermission(uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // the grant still lasts for this session
            }
            treeUri = uri;
            folderStatus.setText(describeTree(uri));
            updateReadyState();
        }
    }

    private void loadSource(Uri uri) {
        sourceUri = uri;
        sourceName = displayName(uri);
        items = new ArrayList<>();
        fileCount = 0;
        contentBytes = 0;
        viewContentsButton.setVisibility(View.GONE);
        sourceStatus.setText("Reading " + sourceName + "…");
        updateReadyState();

        worker.execute(() -> {
            try (RandomSource source = DocSource.open(this, sourceUri, null)) {
                byte[] head = new byte[4];
                source.readFully(0, head, 0, Math.min(4, (int) source.size()));
                Probe probe = new Probe();
                probe.size = source.size();
                if (StfsPackage.looksLikeStfs(head, 4)) {
                    StfsPackage pkg = StfsPackage.open(source);
                    probe.kind = "STFS package · " + pkg.magic().trim();
                    probe.title = pkg.gameName();
                    probe.items = new ArrayList<>(pkg.entries());
                } else {
                    XisoImage iso = XisoImage.open(source);
                    probe.kind = "Xbox ISO image";
                    probe.items = new ArrayList<>(iso.list());
                }
                for (Item item : probe.items) {
                    if (!item.isDir()) {
                        probe.files++;
                        probe.bytes += item.size();
                    }
                }
                ui.post(() -> applyProbe(probe));
            } catch (Exception e) {
                ui.post(() -> {
                    sourceUri = null;
                    sourceStatus.setText("This file could not be read.");
                    updateReadyState();
                    showError(describe(e));
                });
            }
        });
    }

    private void applyProbe(Probe probe) {
        items = probe.items;
        fileCount = probe.files;
        contentBytes = probe.bytes;

        StringBuilder status = new StringBuilder();
        status.append(sourceName).append('\n')
                .append(Names.formatSize(probe.size)).append(" · ").append(probe.kind);
        if (probe.title != null && !probe.title.trim().isEmpty()) {
            status.append('\n').append(probe.title.trim());
        }
        status.append('\n').append(probe.files).append(" files · ")
                .append(Names.formatSize(probe.bytes));
        sourceStatus.setText(status.toString());

        viewContentsButton.setVisibility(probe.items.isEmpty() ? View.GONE : View.VISIBLE);
        if (folderName.getText().toString().trim().isEmpty()) {
            String base = probe.title != null && !probe.title.trim().isEmpty()
                    ? Names.sanitize(probe.title.trim())
                    : Names.baseName(sourceName);
            folderName.setText(base);
        }
        updateReadyState();
    }

    private void showContents() {
        if (items.isEmpty()) {
            return;
        }
        int limit = Math.min(items.size(), 5000);
        List<String> lines = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            Item item = items.get(i);
            lines.add(item.isDir()
                    ? item.path()
                    : item.path() + "   ·   " + Names.formatSize(item.size()));
        }
        if (items.size() > limit) {
            lines.add("… " + (items.size() - limit) + " more");
        }
        ListView list = new ListView(this);
        list.setBackgroundColor(CARD);
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, lines));
        new AlertDialog.Builder(this)
                .setTitle(fileCount + " files · " + Names.formatSize(contentBytes))
                .setView(list)
                .setPositiveButton("Close", null)
                .show();
    }

    // ------------------------------------------------------------ extraction

    private void startExtraction() {
        if (busy || sourceUri == null || treeUri == null) {
            return;
        }
        final String folder = folderName.getText().toString().trim();
        final boolean skip = skipJunk.isChecked();
        busy = true;
        cancelRequested = false;
        extractButton.setEnabled(false);
        cancelButton.setEnabled(true);
        cancelButton.setText("Cancel");
        cancelButton.setVisibility(View.VISIBLE);
        progress.setVisibility(View.VISIBLE);
        progress.setProgress(0);
        progressLabel.setVisibility(View.VISIBLE);
        progressLabel.setText("Opening package…");
        summary.setText("");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final long startedAt = SystemClock.elapsedRealtime();

        worker.execute(() -> {
            try (RandomSource source = DocSource.open(this, sourceUri, total ->
                    ui.post(() -> progressLabel.setText(
                            "Copying file into app cache (" + Names.formatSize(total) + ")…")))) {
                Sink sink = new SafSink(getContentResolver(), treeUri, folder);
                Extractor.Options options = new Extractor.Options();
                options.skipJunk = skip;
                Extractor.Listener listener = new ProgressListener();
                Extractor.Result result;
                byte[] head = new byte[4];
                source.readFully(0, head, 0, Math.min(4, (int) source.size()));
                if (StfsPackage.looksLikeStfs(head, 4)) {
                    result = Extractor.extractStfs(StfsPackage.open(source), null, sink, options, listener);
                } else {
                    result = Extractor.extractXiso(XisoImage.open(source), null, sink, options, listener);
                }
                sink.close();
                long seconds = Math.max(1, (SystemClock.elapsedRealtime() - startedAt) / 1000);
                ui.post(() -> finishExtraction(result, folder, seconds));
            } catch (Exception e) {
                ui.post(() -> failExtraction(e));
            }
        });
    }

    private final class ProgressListener implements Extractor.Listener {
        private long totalBytes;
        private long lastPost;
        private long lastFilePost;

        @Override
        public void onPlan(int count, long bytes) {
            totalBytes = bytes;
            ui.post(() -> {
                progress.setProgress(0);
                progressLabel.setText(count + " files · " + Names.formatSize(bytes));
            });
        }

        @Override
        public void onFile(String relPath, int index, int count, long fileSize) {
            long now = SystemClock.uptimeMillis();
            if (now - lastFilePost < 90 && index != count) {
                return;
            }
            lastFilePost = now;
            String label = index + " / " + count + "   " + relPath;
            ui.post(() -> progressLabel.setText(label));
        }

        @Override
        public void onBytes(long writtenThisFile, long bytesSoFar) {
            long now = SystemClock.uptimeMillis();
            if (now - lastPost < 120) {
                return;
            }
            lastPost = now;
            int value = totalBytes > 0 ? (int) Math.min(1000, bytesSoFar * 1000 / totalBytes) : 0;
            ui.post(() -> progress.setProgress(value));
        }

        @Override
        public boolean isCancelled() {
            return cancelRequested;
        }
    }

    private void finishExtraction(Extractor.Result result, String folder, long seconds) {
        busy = false;
        cancelRequested = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cancelButton.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        progressLabel.setVisibility(View.GONE);
        updateReadyState();

        String destination = folder.isEmpty() ? describeTree(treeUri) : describeTree(treeUri) + "/" + folder;
        StringBuilder message = new StringBuilder();
        if (result.cancelled) {
            message.append("Stopped after ").append(result.files).append(" files.");
        } else {
            message.append("Extracted ").append(result.files).append(" files (")
                    .append(Names.formatSize(result.bytes)).append(") in ")
                    .append(seconds).append(" s.");
        }
        message.append('\n').append(destination);
        if (!result.failures.isEmpty()) {
            message.append('\n').append(result.failures.size()).append(" file(s) failed.");
        }
        summary.setText(message.toString());
        Toast.makeText(this, result.cancelled ? "Extraction stopped" : "Extraction finished",
                Toast.LENGTH_SHORT).show();
    }

    private void failExtraction(Exception e) {
        busy = false;
        cancelRequested = false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        cancelButton.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
        progressLabel.setVisibility(View.GONE);
        updateReadyState();
        showError(describe(e));
    }

    // ----------------------------------------------------------------- misc

    private void updateReadyState() {
        extractButton.setEnabled(!busy && sourceUri != null && treeUri != null);
        extractButton.setAlpha(busy ? 0.6f : 1f);
    }

    private String displayName(Uri uri) {
        String[] projection = {OpenableColumns.DISPLAY_NAME};
        Cursor cursor = null;
        try {
            // DocumentsProvider only implements the O+ (Bundle) query form.
            cursor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? getContentResolver().query(uri, projection, new Bundle(), null)
                    : getContentResolver().query(uri, projection, null, null, null);
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                String name = cursor.getString(0);
                if (name != null && !name.isEmpty()) {
                    return name;
                }
            }
        } catch (RuntimeException ignored) {
            // fall back to the last path segment
        } finally {
            if (cursor != null) {
                cursor.close();
            }
        }
        String last = uri.getLastPathSegment();
        return last == null ? "package" : last;
    }

    private String describeTree(Uri uri) {
        try {
            String id = DocumentsContract.getTreeDocumentId(uri);
            int colon = id.indexOf(':');
            if (colon < 0) {
                return id;
            }
            String volume = id.substring(0, colon);
            String path = id.substring(colon + 1);
            String root = "primary".equals(volume) ? "Internal storage" : volume;
            return path.isEmpty() ? root : root + "/" + path;
        } catch (RuntimeException e) {
            return String.valueOf(uri);
        }
    }

    private void showError(String message) {
        new AlertDialog.Builder(this)
                .setTitle("Something went wrong")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            return e.getClass().getSimpleName();
        }
        return message;
    }

    private static final class Probe {
        long size;
        String kind = "";
        String title;
        List<Item> items = new ArrayList<>();
        int files;
        long bytes;
    }
}
