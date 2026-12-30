package dev.xbla.extract.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Xbox / Xbox 360 disc image (XDVDFS, a.k.a. XISO).
 *
 * <p>Supports XGD1, XGD2, XGD3 and original Xbox layout offsets.
 * Format reference: https://xboxdevwiki.net/XDVDFS
 */
public final class XisoImage {

    public static final int SECTOR_SIZE = 2048;
    private static final byte[] MAGIC = "MICROSOFT*XBOX*MEDIA".getBytes(StandardCharsets.US_ASCII);
    private static final long HEADER_OFFSET = 0x10000;
    private static final long[] SEARCH_OFFSETS = {0L, 0x0FD90000L, 0x02080000L, 0x18300000L};
    private static final int ATTR_DIRECTORY = 0x10;
    private static final int MAX_DEPTH = 64;

    public static final class Entry implements Item {
        public final String name;
        public final String path;
        public final long sector;
        public final long size;
        public final boolean isDir;

        Entry(String name, String path, long sector, long size, boolean isDir) {
            this.name = name;
            this.path = path;
            this.sector = sector;
            this.size = size;
            this.isDir = isDir;
        }

        @Override
        public String path() {
            return path;
        }

        @Override
        public long size() {
            return size;
        }

        @Override
        public boolean isDir() {
            return isDir;
        }
    }

    private final RandomSource src;
    private final long volumeOffset;
    private final long rootSector;
    private final long rootSize;

    private XisoImage(RandomSource src, long volumeOffset, long rootSector, long rootSize) {
        this.src = src;
        this.volumeOffset = volumeOffset;
        this.rootSector = rootSector;
        this.rootSize = rootSize;
    }

    public static XisoImage open(RandomSource src) throws IOException {
        byte[] magic = new byte[MAGIC.length];
        byte[] numbers = new byte[8];
        for (long offset : SEARCH_OFFSETS) {
            if (src.size() < HEADER_OFFSET + offset + MAGIC.length + 8) {
                continue;
            }
            src.readFully(HEADER_OFFSET + offset, magic, 0, MAGIC.length);
            if (!matches(magic)) {
                continue;
            }
            src.readFully(HEADER_OFFSET + offset + MAGIC.length, numbers, 0, 8);
            long rootSector = StfsPackage.u32le(numbers, 0);
            long rootSize = StfsPackage.u32le(numbers, 4);
            return new XisoImage(src, offset, rootSector, rootSize);
        }
        throw new IOException("Not a valid Xbox ISO image (no XDVDFS volume descriptor found)");
    }

    private static boolean matches(byte[] candidate) {
        for (int i = 0; i < MAGIC.length; i++) {
            if (candidate[i] != MAGIC[i]) {
                return false;
            }
        }
        return true;
    }

    public List<Entry> list() throws IOException {
        List<Entry> entries = new ArrayList<>();
        readTable(rootSector, "", rootSize > 0 ? rootSize : (long) SECTOR_SIZE * 64, 0, entries, new HashSet<String>());
        return entries;
    }

    private void readTable(long sector, String parentPath, long tableSize, int depth,
                           List<Entry> out, Set<String> seen) throws IOException {
        if (depth > MAX_DEPTH) {
            return;
        }
        long dirStart = sector * SECTOR_SIZE + volumeOffset;
        byte[] head = new byte[2];
        byte[] rest = new byte[12];
        byte[] nameBytes = new byte[255];
        long pos = 0;

        while (pos < tableSize) {
            if (dirStart + pos + 2 > src.size()) {
                break;
            }
            src.readFully(dirStart + pos, head, 0, 2);
            int leftOffset = StfsPackage.u16le(head, 0);
            if (leftOffset == 0xFFFF) {
                pos = (pos / SECTOR_SIZE + 1) * SECTOR_SIZE;
                continue;
            }
            if (dirStart + pos + 14 > src.size()) {
                break;
            }
            src.readFully(dirStart + pos + 2, rest, 0, 12);
            long startSector = StfsPackage.u32le(rest, 2);
            long fileSize = StfsPackage.u32le(rest, 6);
            int attrs = rest[10] & 0xFF;
            int nameLen = rest[11] & 0xFF;

            if (nameLen == 0 || nameLen > 255) {
                break;
            }
            if (dirStart + pos + 14 + nameLen > src.size()) {
                break;
            }
            src.readFully(dirStart + pos + 14, nameBytes, 0, nameLen);
            String name = StfsPackage.ascii(nameBytes, 0, nameLen);

            long entrySize = (14L + nameLen + 3) & ~3L;
            boolean isDir = (attrs & ATTR_DIRECTORY) != 0;
            String fullPath = parentPath + name;

            out.add(new Entry(name, fullPath, startSector, isDir ? 0 : fileSize, isDir));

            if (isDir) {
                String key = startSector + ":" + parentPath;
                if (!seen.contains(key) && startSector > 0 && startSector < 0x300000) {
                    seen.add(key);
                    readTable(startSector, fullPath + "/", fileSize > 0 ? fileSize : SECTOR_SIZE,
                            depth + 1, out, seen);
                }
            }
            pos += entrySize;
        }
    }

    public void extractFile(Entry entry, OutputStream out) throws IOException {
        long position = entry.sector * SECTOR_SIZE + volumeOffset;
        long remaining = entry.size;
        byte[] buffer = new byte[1 << 20];
        while (remaining > 0) {
            int chunk = (int) Math.min(buffer.length, remaining);
            src.readFully(position, buffer, 0, chunk);
            out.write(buffer, 0, chunk);
            position += chunk;
            remaining -= chunk;
        }
    }
}
