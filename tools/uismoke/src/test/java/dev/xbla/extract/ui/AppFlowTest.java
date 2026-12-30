package dev.xbla.extract.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.provider.DocumentsContract;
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
    private ActivityController<MainActivity> controller;
    private MainActivity activity;

    @Before
    public void setUp() throws Exception {
        storage = temp.newFolder("docroot");
        SafSinkTest.registerProvider(storage, "dev.xbla.flowdocs");
        treeUri = DocumentsContract.buildTreeDocumentUri("dev.xbla.flowdocs", "root");
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        activity = controller.get();
    }

    private File copyFixture(String name) throws Exception {
        File fixture = new File(System.getProperty("user.dir"), "../../tools/fixtures/" + name);
        assertTrue("run tools/make_fixtures.py first: " + fixture, fixture.isFile());
        File target = new File(storage, name);
        Files.copy(fixture.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    private void pick(String documentId) throws Exception {
        Uri uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, "root/" + documentId);
        activity.onActivityResult(REQUEST_PICK_FILE, Activity.RESULT_OK, new Intent().setData(uri));
        await(() -> !activity.folderName.getText().toString().isEmpty(), "package to be read");
    }

    private void pickFolderAndExtract() throws Exception {
        activity.onActivityResult(REQUEST_PICK_FOLDER, Activity.RESULT_OK,
                new Intent().setData(treeUri));
        assertTrue("extract enabled once both picks are done", activity.extractButton.isEnabled());
        activity.extractButton.performClick();
        await(() -> !activity.busy && activity.summary.getText().length() > 0,
                "extraction to finish");
    }

    @Test
    public void extractsAPackageThroughTheUi() throws Exception {
        copyFixture("Synthetic Arcade Game");
        pick("Synthetic Arcade Game");
        assertEquals("Test Arcade Title", activity.folderName.getText().toString());
        pickFolderAndExtract();

        assertTrue("summary names the destination: " + activity.summary.getText(),
                activity.summary.getText().toString().contains("Test Arcade Title"));

        File game = new File(storage, "Test Arcade Title/Content/0000000000000000/000D0000");
        File xex = new File(game, "default.xex");
        assertTrue("default.xex written", xex.isFile());
        assertEquals(2052, xex.length());
        assertEquals(0x3000, new File(game, "media/big.bin").length());
        assertTrue(new File(game, "ArcadeInfo.xml").isFile());
        assertFalse("junk skipped", new File(game, "Thumbs.db").exists());
        assertFalse("empty folder skipped", new File(game, "emptydir").exists());

        byte[] head = new byte[4];
        System.arraycopy(Files.readAllBytes(xex.toPath()), 0, head, 0, 4);
        assertArrayEquals("XEX2".getBytes("US-ASCII"), head);
    }

    @Test
    public void extractsAnIsoThroughTheUi() throws Exception {
        copyFixture("Iso Game.iso");
        pick("Iso Game.iso");
        assertEquals("Iso Game", activity.folderName.getText().toString());
        pickFolderAndExtract();

        File game = new File(storage, "Iso Game");
        assertTrue(new File(game, "default.xex").isFile());
        assertEquals(6169, new File(game, "media/title.png").length());
        assertEquals(9000, new File(game, "media/audio/theme.wma").length());
        assertEquals(70000, new File(game, "Content/data.bin").length());
        assertEquals(0, new File(game, "zero.bin").length());
        assertFalse("junk skipped", new File(game, "Thumbs.db").exists());
    }

    @Test
    public void unreadableFileIsRejectedBeforeExtraction() throws Exception {
        Files.write(new File(storage, "notes.txt").toPath(), "not a package".getBytes("US-ASCII"));
        Uri uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, "root/notes.txt");
        activity.onActivityResult(REQUEST_PICK_FILE, Activity.RESULT_OK, new Intent().setData(uri));

        await(() -> UiText.STATUS_UNREADABLE.equals(activity.sourceStatus.getText().toString()),
                "the file to be rejected");
        activity.onActivityResult(REQUEST_PICK_FOLDER, Activity.RESULT_OK,
                new Intent().setData(treeUri));
        assertFalse("extract stays disabled", activity.extractButton.isEnabled());
    }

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
}
