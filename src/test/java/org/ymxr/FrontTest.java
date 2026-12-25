package org.ymxr;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.dtx.Dtx;
import org.junit.jupiter.api.Test;

/**
 * Checks the figures about the front of a set (BINARIES.md 3.5) in
 * performance.md, A set with a front. It compares the tunes of the kit at 50
 * Hz, as ymxr-sndh -carried writes them, with the same set without a front,
 * as releases up to 0.41.1 wrote it. set_front.py plays both kinds of files
 * (RigCallsTest).
 */
final class FrontTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");
    private static final Path DOC = Path.of("doc/performance.md");
    private static final String TABLE = "file";

    /** The DTX3 tune files of the kit at 50 Hz, by name. */
    private static List<Path> kit() throws IOException {
        List<Path> out = new ArrayList<>();
        try (Stream<Path> at = Files.list(KIT)) {
            for (Path one : at.filter(p -> p.toString().endsWith(".ymxr")
                    && !p.endsWith("wrong-version.ymxr")).sorted().toList()) {
                byte[] file = Files.readAllBytes(one);
                if (Tune.getWord(file, Tune.FRAME_RATE_AT) == 50
                        && TuneFile.read(file).packed()[3] == Dtx.DTX3) {
                    out.add(one);
                }
            }
        }
        return out;
    }

    private static String number(long value) {
        return String.format(java.util.Locale.ROOT, "%,d", value);
    }

    @Test
    void theKitsSetHasOneReaderBehindAFront() throws Exception {
        List<Path> kit = kit();
        List<String> command = new ArrayList<>(List.of(
                ProcessHandle.current().info().command().orElse("java"),
                "-cp", System.getProperty("java.class.path"), "org.ymxr.Sndh", "-carried"));
        kit.forEach(one -> command.add(one.toString()));
        Process run = new ProcessBuilder(command).redirectInput(ProcessBuilder.Redirect.from(
                new java.io.File("/dev/null"))).start();
        byte[][] said = new byte[1][];
        Thread reading = Thread.ofVirtual().start(() -> {
            try (InputStream err = run.getErrorStream()) {
                said[0] = err.readAllBytes();
            } catch (IOException failed) {
                said[0] = new byte[0];
            }
        });
        byte[] sndh = run.getInputStream().readAllBytes();
        assertEquals(0, run.waitFor());
        reading.join();
        String report = new String(said[0], UTF_8);

        // the file as the tool writes it, with a front
        int header = Sndh.even(Tune.getWord(sndh, 2) + 2);
        int core = Front.core(sndh, header);
        assertTrue(core > header, "the kit's set has a front");
        List<byte[]> files = new ArrayList<>();
        for (Path one : kit) {
            files.add(Files.readAllBytes(one));
        }
        Bound.Set apart = Bound.of(files);
        Bound.Set one = Front.oneReader(apart, files);
        String doc = Files.readString(DOC);
        assertEquals(kit.size() + "", doc.replaceAll("(?s).*\\*\\*The kit's (\\d+) DTX3"
                + " tunes at 50 Hz.*", "$1"), "the count of the kit's DTX3 tunes at 50 Hz");
        List<String> with = Figures.row(doc, TABLE, "DTX3 at unit 2, with a front");
        assertEquals(List.of(number(one.images().size()), number(bytes(one)),
                number(sndh.length)), with);
        assertTrue(report.contains("the images: 1 image of " + bytes(one) + " bytes"), report);
        assertTrue(report.contains("the front: " + (core - header) + " bytes"), report);

        // the same set without a front: its tags, its core and its workspace
        int flags = Tune.getWord(sndh, core + Sndh.CORE_FLAGS_AT);
        byte[] carried = Binaries.core((flags & Sndh.CORE_MONITOR) != 0,
                (flags & Sndh.CORE_LEAN) != 0, (flags & Sndh.CORE_PCREL) != 0,
                (flags & Sndh.CORE_DEFER) != 0, (flags & Sndh.CORE_MAP) != 0);
        int work = header + Tune.getLong(sndh, header + Sndh.CORE_WORK_AT);
        byte[] without = Sndh.combine(carried, apart, Arrays.copyOfRange(sndh, 12, header),
                sndh.length - work);
        assertEquals(Sndh.even(Tune.getWord(without, 2) + 2), header, "the tags of both");
        List<String> apartRow = Figures.row(doc, TABLE, "DTX3 at unit 2, without a front");
        assertEquals(List.of(number(apart.images().size()), number(bytes(apart)),
                number(without.length)), apartRow);
        long saved = without.length - sndh.length;
        assertTrue(doc.contains("The file shrank by\n" + number(saved) + " bytes, "
                        + String.format(java.util.Locale.ROOT, "%.1f%%",
                        100.0 * saved / without.length) + "."),
                "the change of the file");
    }

    /** The size of the images of a set, as in the report. */
    private static int bytes(Bound.Set set) {
        return set.images().stream().mapToInt(image -> image.length).sum();
    }
}
