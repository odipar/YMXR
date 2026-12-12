package org.ymxr;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** The Java model on a tune file: RunTicked file L mapped defers frames. */
public final class RunTicked {
    public static void main(String[] args) throws Exception {
        TuneFile tune = TuneFile.read(Files.readAllBytes(Path.of(args[0])));
        long length = Long.parseLong(args[1]);
        boolean mapped = args[2].equals("1");
        boolean defers = args[3].equals("1");
        int frames = Integer.parseInt(args[4]);
        Ticked.Core core = Ticked.Core.carried(mapped, defers);
        Ticked.Run run = Ticked.run(tune, length, core, frames);
        StringBuilder out = new StringBuilder("wrong");
        if (run != null) {
            for (Ticked.Read read : run.otherwise()) {
                out.append(' ').append(read.frame()).append(':').append(read.effect());
            }
        }
        System.err.println(out);
    }
}
