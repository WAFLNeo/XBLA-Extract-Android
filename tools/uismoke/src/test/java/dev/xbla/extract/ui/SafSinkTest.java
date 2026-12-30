package dev.xbla.extract.ui;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsProvider;
import dev.xbla.extract.core.Extractor;
import dev.xbla.extract.core.FileRandomSource;
import dev.xbla.extract.core.RandomSource;
import dev.xbla.extract.core.Sink;
import dev.xbla.extract.core.StfsPackage;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;

/**
 * Drives the real {@link SafSink} and {@link DocSource} against a real DocumentsProvider, so the
 * Storage Access Framework plumbing is exercised the same way it is on a device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class SafSinkTest {

    private static final String AUTHORITY = "dev.xbla.testdocs";
    private static final String ROOT_ID = "root";

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    private File storage;
    private ContentResolver resolver;

    @Before
    public void setUp() throws Exception {
        storage = temp.newFolder("docroot");
        registerProvider(storage, AUTHORITY);
        resolver = RuntimeEnvironment.getApplication().getContentResolver();
    }

    /** DocumentsProvider only attaches when exported and protected by MANAGE_DOCUMENTS. */
    static void registerProvider(File root, String authority) {
        TestDocumentsProvider.root = root;
        TestDocumentsProvider provider = new TestDocumentsProvider();
        ProviderInfo info = new ProviderInfo();
        info.authority = authority;
        info.exported = true;
        info.grantUriPermissions = true;
        info.readPermission = android.Manifest.permission.MANAGE_DOCUMENTS;
        info.writePermission = android.Manifest.permission.MANAGE_DOCUMENTS;
        info.packageName = "dev.xbla.extract";
        info.applicationInfo = RuntimeEnvironment.getApplication().getApplicationInfo();
        provider.attachInfo(RuntimeEnvironment.getApplication(), info);
        ShadowContentResolver.registerProviderInternal(authority, provider);
    }

    private static File fixture() {
        File file = new File(System.getProperty("user.dir"),
                "../../tools/fixtures/Synthetic Arcade Game");
        assertTrue("run tools/make_fixtures.py first: " + file, file.isFile());
        return file;
    }

    @Test
    public void extractsPackageIntoDocumentTree() throws Exception {
        Uri treeUri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID);
        Extractor.Options options = new Extractor.Options();
        options.skipJunk = true;

        Extractor.Result result;
        try (RandomSource source = new FileRandomSource(fixture())) {
            Sink sink = new SafSink(resolver, treeUri, "Synthetic Arcade Game");
            StfsPackage pkg = StfsPackage.open(source);
            result = Extractor.extractStfs(pkg, null, sink, options, noListener());
            sink.close();
        }

        assertEquals(4, result.files);
        assertTrue(result.failures.toString(), result.failures.isEmpty());

        File game = new File(storage, "Synthetic Arcade Game");
        File xex = new File(game, "Content/0000000000000000/000D0000/default.xex");
        File media = new File(game, "Content/0000000000000000/000D0000/media");
        assertTrue("default.xex exists", xex.isFile());
        assertTrue("big.bin exists", new File(media, "big.bin").isFile());
        assertTrue("title.png exists", new File(media, "title.png").isFile());

        assertFalse("junk file skipped", new File(xex.getParentFile(), "Thumbs.db").exists());
        assertFalse("empty folder skipped", new File(xex.getParentFile(), "emptydir").exists());

        byte[] expected = readFixtureFile("Content/0000000000000000/000D0000/default.xex");
        assertArrayEquals(expected, Files.readAllBytes(xex.toPath()));
        assertEquals(0x3000, new File(media, "big.bin").length());
    }

    @Test
    public void reExtractingOverwritesInsteadOfDuplicating() throws Exception {
        Uri treeUri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID);
        for (int pass = 0; pass < 2; pass++) {
            try (RandomSource source = new FileRandomSource(fixture())) {
                Sink sink = new SafSink(resolver, treeUri, "Game");
                Extractor.Result result = Extractor.extractStfs(StfsPackage.open(source), null, sink,
                        new Extractor.Options(), noListener());
                sink.close();
                assertEquals(4, result.files);
            }
        }
        File[] top = new File(storage, "Game").listFiles();
        assertEquals(1, top.length);
        assertEquals("Content", top[0].getName());
    }

    @Test
    public void docSourceReadsBackTheExtractedFile() throws Exception {
        Uri treeUri = DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID);
        try (RandomSource source = new FileRandomSource(fixture())) {
            Sink sink = new SafSink(resolver, treeUri, "Game");
            Extractor.extractStfs(StfsPackage.open(source), null, sink, new Extractor.Options(),
                    noListener());
            sink.close();
        }

        Uri documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri,
                ROOT_ID + "/Game/Content/0000000000000000/000D0000/media/big.bin");
        try (RandomSource document = DocSource.open(RuntimeEnvironment.getApplication(),
                documentUri, null)) {
            assertEquals(0x3000, document.size());
            byte[] tail = new byte[16];
            document.readFully(0x3000 - 16, tail, 0, 16);
            byte[] expected = readFixtureFile("Content/0000000000000000/000D0000/media/big.bin");
            byte[] expectedTail = new byte[16];
            System.arraycopy(expected, expected.length - 16, expectedTail, 0, 16);
            assertArrayEquals(expectedTail, tail);
        }
    }

    private static byte[] readFixtureFile(String relative) throws IOException {
        try (RandomSource source = new FileRandomSource(fixture())) {
            StfsPackage pkg = StfsPackage.open(source);
            for (StfsPackage.Entry entry : pkg.entries()) {
                if (!entry.isDir && entry.path.equals(relative)) {
                    return pkg.readFile(entry, 1 << 20);
                }
            }
        }
        throw new AssertionError("fixture entry not found: " + relative);
    }

    private static Extractor.Listener noListener() {
        return new Extractor.Listener() {
            @Override
            public void onPlan(int fileCount, long totalBytes) {
            }

            @Override
            public void onFile(String relPath, int index, int fileCount, long fileSize) {
            }

            @Override
            public void onBytes(long writtenThisFile, long bytesSoFar) {
            }

            @Override
            public boolean isCancelled() {
                return false;
            }
        };
    }

    /** Minimal DocumentsProvider backed by a folder on disk. */
    public static final class TestDocumentsProvider extends DocumentsProvider {

        static File root;
        private static final String[] DOCUMENT_PROJECTION = {
                Document.COLUMN_DOCUMENT_ID,
                Document.COLUMN_DISPLAY_NAME,
                Document.COLUMN_MIME_TYPE,
                Document.COLUMN_SIZE,
        };

        @Override
        public Cursor queryRoots(String[] projection) {
            MatrixCursor cursor = new MatrixCursor(
                    new String[]{android.provider.DocumentsContract.Root.COLUMN_ROOT_ID,
                            android.provider.DocumentsContract.Root.COLUMN_DOCUMENT_ID});
            cursor.addRow(new Object[]{ROOT_ID, ROOT_ID});
            return cursor;
        }

        @Override
        public Cursor queryDocument(String documentId, String[] projection)
                throws FileNotFoundException {
            return cursor(projection, fileFor(documentId));
        }

        @Override
        public Cursor queryChildDocuments(String parentDocumentId, String[] projection,
                                          String sortOrder) throws FileNotFoundException {
            File[] children = fileFor(parentDocumentId).listFiles();
            return cursor(projection, children == null ? new File[0] : children);
        }

        @Override
        public ParcelFileDescriptor openDocument(String documentId, String mode,
                                                 CancellationSignal signal)
                throws FileNotFoundException {
            return ParcelFileDescriptor.open(fileFor(documentId), ParcelFileDescriptor.parseMode(mode));
        }

        @Override
        public String createDocument(String parentDocumentId, String mimeType, String displayName)
                throws FileNotFoundException {
            File target = new File(fileFor(parentDocumentId), displayName);
            try {
                if (Document.MIME_TYPE_DIR.equals(mimeType)) {
                    if (!target.isDirectory() && !target.mkdirs()) {
                        throw new FileNotFoundException("mkdir failed: " + target);
                    }
                } else if (!target.createNewFile() && !target.isFile()) {
                    throw new FileNotFoundException("create failed: " + target);
                }
            } catch (IOException e) {
                throw new FileNotFoundException(e.getMessage());
            }
            return documentIdOf(target);
        }

        @Override
        public void deleteDocument(String documentId) throws FileNotFoundException {
            if (!fileFor(documentId).delete()) {
                throw new FileNotFoundException("delete failed: " + documentId);
            }
        }

        @Override
        public boolean isChildDocument(String parentDocumentId, String documentId) {
            return documentId.equals(parentDocumentId)
                    || documentId.startsWith(parentDocumentId + "/");
        }

        @Override
        public boolean onCreate() {
            return true;
        }

        private static MatrixCursor cursor(String[] projection, File... files) {
            String[] columns = projection != null ? projection : DOCUMENT_PROJECTION;
            MatrixCursor cursor = new MatrixCursor(columns);
            for (File file : files) {
                cursor.addRow(row(columns, file));
            }
            return cursor;
        }

        private static Object[] row(String[] columns, File file) {
            Object[] values = new Object[columns.length];
            for (int i = 0; i < columns.length; i++) {
                switch (columns[i]) {
                    case Document.COLUMN_DOCUMENT_ID:
                        values[i] = documentIdOf(file);
                        break;
                    case Document.COLUMN_DISPLAY_NAME:
                        values[i] = file.getName();
                        break;
                    case Document.COLUMN_MIME_TYPE:
                        values[i] = file.isDirectory()
                                ? Document.MIME_TYPE_DIR : "application/octet-stream";
                        break;
                    case Document.COLUMN_SIZE:
                        values[i] = file.length();
                        break;
                    case Document.COLUMN_LAST_MODIFIED:
                        values[i] = file.lastModified();
                        break;
                    case Document.COLUMN_FLAGS:
                        values[i] = 0;
                        break;
                    default:
                        values[i] = null;
                }
            }
            return values;
        }

        private static String documentIdOf(File file) {
            String path = root.toURI().relativize(file.toURI()).getPath();
            while (path.endsWith("/")) {
                path = path.substring(0, path.length() - 1);
            }
            return path.isEmpty() ? ROOT_ID : ROOT_ID + "/" + path;
        }

        private static File fileFor(String documentId) throws FileNotFoundException {
            if (ROOT_ID.equals(documentId)) {
                return root;
            }
            if (!documentId.startsWith(ROOT_ID + "/")) {
                throw new FileNotFoundException(documentId);
            }
            return new File(root, documentId.substring(ROOT_ID.length() + 1));
        }
    }

    @SuppressWarnings("unused")
    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) > 0) {
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
