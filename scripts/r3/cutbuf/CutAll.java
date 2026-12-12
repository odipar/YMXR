package org.ymxr;

import java.nio.file.Path;

/** Cuts the table of each buffered core, one after another, and prints
 *  each failure: the check of Binaries, without its stop at the first.
 *  Exit 1 where a cut fails. */
public final class CutAll {
    public static void main(String[] args) throws Exception {
        Path rmac = Path.of(args[0]);
        Path sources = Path.of(args[1]);
        int cut = 0;
        int failed = 0;
        for (Binaries.Binary binary : Binaries.all()) {
            if (!binary.name().contains("-buf") || !Pieces.cuts(binary)) {
                continue;
            }
            try {
                Pieces.cut(rmac, sources, binary);
                System.out.println(binary.name() + ": cut");
                cut++;
            } catch (IllegalStateException e) {
                System.out.println(binary.name() + ": " + e.getMessage());
                failed++;
            }
        }
        System.out.println(cut + " cut, " + failed + " failed");
        System.exit(failed == 0 ? 0 : 1);
    }
}
