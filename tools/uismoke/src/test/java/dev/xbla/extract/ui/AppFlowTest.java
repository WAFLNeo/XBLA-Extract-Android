package dev.xbla.extract.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.function.BooleanSupplier;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** Drives the whole activity: choose a package, choose a folder, press extract. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class AppFlowTest {

    private static final int REQUEST_PICK_FILE = 11;
    private static final int REQUEST_PICK_FOLDER = 12;

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File storage;
    private Uri treeUri;

    @Before
    public void setUp() throws Exception {
        storage = temp.newFolder("docroot");
        File fixture = new File(System.getProperty("user.dir"),
                "../../tools/fixtures/Synthetic Arcade Game");
        assertTrue("run tools/make_fixtures.py first: " + fixture, fixture.isFile());
        Files.copy(fixture.toPath(), new File(storage, "Test Game").toPath(),
                StandardCopyOption.REPLACE_EXISTING);

        SafSinkTest.registerProvider(storage, "dev.xbla.flowdocs");
        treeUri = DocumentsContract.buildTreeDocumentUri("dev.xbla.flowdocs", "root");
    }

    @Test
    public void extractsAPackageThroughTheUi() throws Exception {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        View content = activity.findViewById(android.R.id.content);

        Uri packageUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, "root/Test Game");
        activity.onActivityResult(REQUEST_PICK_FILE, Activity.RESULT_OK,
                new Intent().setData(packageUri));

        EditText folderField = find(content, EditText.class);
        await(() -> !folderField.getText().toString().isEmpty(), "package to be read");
        assertEquals("Test Arcade Title", folderField.getText().toString());

        activity.onActivityResult(REQUEST_PICK_FOLDER, Activity.RESULT_OK,
                new Intent().setData(treeUri));

        Button extract = findButton(content, "Extract to folder");
        assertNotNull(extract);
        assertTrue("extract enabled once both picks are done", extract.isEnabled());
        extract.performClick();

        await(() -> {
            TextView summary = findSummary(content);
            return summary != null && summary.getText().toString().contains("Extracted");
        }, "extraction to finish");

        File game = new File(storage, "Test Arcade Title/Content/0000000000000000/000D0000");
        File xex = new File(game, "default.xex");
        assertTrue("default.xex written", xex.isFile());
        assertEquals(2052, xex.length());
        assertEquals(0x3000, new File(game, "media/big.bin").length());
        assertTrue(new File(game, "ArcadeInfo.xml").isFile());
        assertFalse("junk skipped", new File(game, "Thumbs.db").exists());
        assertFalse("empty folder skipped", new File(game, "emptydir").exists());

        byte[] expected = "XEX2".getBytes("US-ASCII");
        byte[] head = new byte[4];
        System.arraycopy(Files.readAllBytes(xex.toPath()), 0, head, 0, 4);
        assertArrayEquals(expected, head);

        assertTrue(findSummary(content).getText().toString().contains("4 files"));
    }

    @Test
    public void extractsAnIsoThroughTheUi() throws Exception {
        File fixture = new File(System.getProperty("user.dir"), "../../tools/fixtures/Iso Game.iso");
        assertTrue("run tools/make_fixtures.py first: " + fixture, fixture.isFile());
        Files.copy(fixture.toPath(), new File(storage, "Iso Game.iso").toPath(),
                StandardCopyOption.REPLACE_EXISTING);

        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        View content = activity.findViewById(android.R.id.content);

        Uri isoUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, "root/Iso Game.iso");
        activity.onActivityResult(REQUEST_PICK_FILE, Activity.RESULT_OK,
                new Intent().setData(isoUri));

        EditText folderField = find(content, EditText.class);
        await(() -> !folderField.getText().toString().isEmpty(), "ISO to be read");
        assertEquals("Iso Game", folderField.getText().toString());

        activity.onActivityResult(REQUEST_PICK_FOLDER, Activity.RESULT_OK,
                new Intent().setData(treeUri));
        findButton(content, "Extract to folder").performClick();

        await(() -> {
            TextView summary = findSummary(content);
            return summary != null && summary.getText().toString().contains("Extracted");
        }, "ISO extraction to finish");

        File game = new File(storage, "Iso Game");
        assertTrue(new File(game, "default.xex").isFile());
        assertEquals(6169, new File(game, "media/title.png").length());
        assertEquals(9000, new File(game, "media/audio/theme.wma").length());
        assertEquals(70000, new File(game, "Content/data.bin").length());
        assertEquals(0, new File(game, "zero.bin").length());
        assertFalse("junk skipped", new File(game, "Thumbs.db").exists());
        assertTrue(findSummary(content).getText().toString().contains("6 files"));
    }

    // ------------------------------------------------------------- helpers

    private static void await(BooleanSupplier condition, String what) throws Exception {
        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        fail("timed out waiting for " + what);
    }

    @SuppressWarnings("unchecked")
    private static <T extends View> T find(View root, Class<T> type) {
        if (type.isInstance(root)) {
            return (T) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = find(group.getChildAt(i), type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static Button findButton(View root, String label) {
        return findText(root, Button.class, label);
    }

    private static TextView findSummary(View root) {
        return findText(root, TextView.class, "Extracted");
    }

    @SuppressWarnings("unchecked")
    private static <T extends TextView> T findText(View root, Class<T> type, String contains) {
        if (type.isInstance(root)) {
            CharSequence text = ((T) root).getText();
            if (text != null && text.toString().contains(contains)) {
                return (T) root;
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                T found = findText(group.getChildAt(i), type, contains);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
