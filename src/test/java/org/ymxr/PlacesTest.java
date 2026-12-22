package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Tests the check of rule 3 of SPEC.md 6 in a tune file ({@link
 * Check#places}). A start without bit 5 of the control column continues at
 * the place modulo the number of rows of its source (1.8.4). A start of a
 * source that is not in the file must be reported.
 */
final class PlacesTest {

    /**
     * The starts of {@link YmxsTest#outsideRule3a} without bit 5: on another
     * target, with another number of rows, after the tune repeats, and on a
     * timer that has not run yet.
     */
    private static byte[] written() {
        Schema.Made made = Schema.of(Version12.read(YmxsTest.outsideRule3a()));
        byte[][] column = made.columns().column;
        int a = Columns.EFFECT + 2;
        int d = Columns.EFFECT + 4 + 2;
        for (int[] at : new int[][] {{d, 0}, {a, 1}, {a, 2}, {a, 3}}) {
            column[at[0]][at[1]] &= (byte) ~Columns.PLACE_RESET;
        }
        return Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                BuiltTunes.RING, new Report()).file();
    }

    @Test
    void aStartWithBit5At0ReadsARowOfItsSource() {
        assertEquals(List.of(), Check.places(TuneFile.read(written())),
                "the place is a row of the source modulo its R");
    }

    @Test
    void aStartPastTheFilesSourcesIsALine() {
        Schema.Made made = Schema.of(Version12.read(YmxsTest.outsideRule3a()));
        made.columns().column[Columns.EFFECT + 1][2] = (byte) (0x80 | 9);
        byte[] file = Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                BuiltTunes.RING, new Report()).file();
        assertEquals(List.of("2: effect 0 starts source 9, and the file has 3 sources"),
                Check.places(TuneFile.read(file)));
    }

    @Test
    void aTuneFileThisRepositoryWritesFollowsRule3() throws IOException {
        try (Stream<Path> at = Files.list(Path.of("ym/test"))) {
            for (Path dump : at.filter(one -> one.toString().endsWith(".ym")).sorted().toList()) {
                byte[] file = YmToYmxr.convert(Files.readAllBytes(dump), List.of(), new Report())
                        .written().file();
                assertEquals(List.of(), Check.places(TuneFile.read(file)), dump.toString());
            }
        }
        byte[] ours = Tune.write(Schema.of(Version12.read(YmxsTest.outsideRule3a())).columns(),
                Schema.of(Version12.read(YmxsTest.outsideRule3a())).sources(), 50, YmToYmxr.UNIT, BuiltTunes.RING,
                new Report()).file();
        assertEquals(List.of(), Check.places(TuneFile.read(ours)),
                "the writer's bit 5 puts every start inside rule 3");
    }

    /** The tune file with such starts, for the test of both trees ({@code
     *  ParityTest}). */
    static byte[] outsideRule3a() {
        return written();
    }
}
