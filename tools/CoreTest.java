package dev.xbla.extract.core;

import java.io.File;

/** JVM harness: extracts a fixture with the shared core code so it can be diffed against Python. */
public final class CoreTest {

    public static void main(String[] args) throws Exception {
        String mode = args[0];
        if ("clusters".equals(mode)) {
            int[] offsets = {0x1000, 0x2000};
            long[] clusters = {0, 1, 169, 170, 171, 28899, 28900, 49130, 100000, 5000000};
            for (int offset : offsets) {
                for (long cluster : clusters) {
                    System.out.println(offset + " " + cluster + " "
                            + StfsPackage.clusterOffset(cluster, offset));
                }
            }
            return;
        }
        File input = new File(args[1]);
        File output = new File(args[2]);
        output.mkdirs();

        Extractor.Options options = new Extractor.Options();
        Extractor.Listener listener = new Extractor.Listener() {
            @Override
            public void onPlan(int fileCount, long totalBytes) {
                System.out.println("plan: " + fileCount + " files, " + totalBytes + " bytes");
            }

            @Override
            public void onFile(String relPath, int index, int fileCount, long fileSize) {
                System.out.println("  [" + index + "/" + fileCount + "] " + relPath + " (" + fileSize + ")");
            }

            @Override
            public void onBytes(long writtenThisFile, long bytesSoFar) {
            }

            @Override
            public boolean isCancelled() {
                return false;
            }
        };

        try (RandomSource src = new FileRandomSource(input);
             FileSink sink = new FileSink(output)) {
            Extractor.Result result;
            if ("stfs".equals(mode)) {
                StfsPackage pkg = StfsPackage.open(src);
                System.out.println("magic: " + pkg.magic());
                System.out.println("game name: " + pkg.gameName());
                for (Item item : pkg.entries()) {
                    System.out.println("  entry " + item.path() + " size=" + item.size() + " dir=" + item.isDir());
                }
                result = Extractor.extractStfs(pkg, null, sink, options, listener);
            } else {
                XisoImage iso = XisoImage.open(src);
                for (Item item : iso.list()) {
                    System.out.println("  entry " + item.path() + " size=" + item.size() + " dir=" + item.isDir());
                }
                result = Extractor.extractXiso(iso, null, sink, options, listener);
            }
            System.out.println("files=" + result.files + " bytes=" + result.bytes
                    + " cancelled=" + result.cancelled + " failures=" + result.failures);
            if (!result.failures.isEmpty()) {
                System.exit(3);
            }
        }
    }
}
