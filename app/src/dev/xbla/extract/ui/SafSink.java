package dev.xbla.extract.ui;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import dev.xbla.extract.core.Names;
import dev.xbla.extract.core.Sink;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * Writes extracted files into a folder tree the user picked with {@code ACTION_OPEN_DOCUMENT_TREE}.
 *
 * <p>Works with internal storage, SD cards, USB drives and cloud providers without any storage
 * permission, because every write goes through the document provider.
 */
final class SafSink implements Sink {

    private static final String MIME_FILE = "application/octet-stream";

    private final ContentResolver resolver;
    private final Uri treeUri;
    private final Map<String, Uri> directories = new HashMap<>();
    private final Uri root;

    SafSink(ContentResolver resolver, Uri treeUri, String rootFolderName) throws IOException {
        this.resolver = resolver;
        this.treeUri = treeUri;
        Uri treeRoot = DocumentsContract.buildDocumentUriUsingTree(
                treeUri, DocumentsContract.getTreeDocumentId(treeUri));
        if (rootFolderName != null && !rootFolderName.trim().isEmpty()) {
            this.root = findOrCreateDirectory(treeRoot, Names.sanitize(rootFolderName.trim()));
        } else {
            this.root = treeRoot;
        }
    }

    @Override
    public OutputStream create(String fileRelPath) throws IOException {
        String[] segments = split(fileRelPath);
        Uri parent = root;
        for (int i = 0; i < segments.length - 1; i++) {
            parent = findOrCreateDirectory(parent, segments[i]);
        }
        String name = segments[segments.length - 1];
        Uri document = findChild(parent, name);
        if (document == null) {
            document = DocumentsContract.createDocument(resolver, parent, MIME_FILE, name);
        }
        if (document == null) {
            throw new IOException("Cannot create " + fileRelPath);
        }
        OutputStream out = resolver.openOutputStream(document, "wt");
        if (out == null) {
            throw new IOException("Cannot write " + fileRelPath);
        }
        return new BufferedOutputStream(out, 128 * 1024);
    }

    @Override
    public void delete(String fileRelPath) throws IOException {
        String[] segments = split(fileRelPath);
        Uri parent = root;
        for (int i = 0; i < segments.length - 1; i++) {
            parent = findChild(parent, segments[i]);
            if (parent == null) {
                return;
            }
        }
        Uri document = findChild(parent, segments[segments.length - 1]);
        if (document != null) {
            DocumentsContract.deleteDocument(resolver, document);
        }
    }

    @Override
    public void close() {
        directories.clear();
    }

    private String[] split(String relPath) {
        ArrayList<String> parts = new ArrayList<>();
        for (String part : relPath.split("/")) {
            if (!part.isEmpty()) {
                String name = Names.sanitize(part);
                if (name.length() > 120) {
                    name = name.substring(0, 120);
                }
                parts.add(name);
            }
        }
        if (parts.isEmpty()) {
            parts.add("file");
        }
        return parts.toArray(new String[0]);
    }

    private Uri findOrCreateDirectory(Uri parent, String name) throws IOException {
        String key = DocumentsContract.getDocumentId(parent) + "/" + name;
        Uri cached = directories.get(key);
        if (cached != null) {
            return cached;
        }
        Uri existing = findChild(parent, name);
        if (existing == null) {
            existing = DocumentsContract.createDocument(
                    resolver, parent, Document.MIME_TYPE_DIR, name);
        }
        if (existing == null) {
            throw new IOException("Cannot create folder " + name);
        }
        directories.put(key, existing);
        return existing;
    }

    private Uri findChild(Uri parent, String name) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri, DocumentsContract.getDocumentId(parent));
        String[] projection = {Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID};
        try (Cursor cursor = resolver.query(children, projection, null, null, null)) {
            if (cursor == null) {
                return null;
            }
            while (cursor.moveToNext()) {
                if (name.equals(cursor.getString(0))) {
                    return DocumentsContract.buildDocumentUriUsingTree(treeUri, cursor.getString(1));
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        return null;
    }
}
