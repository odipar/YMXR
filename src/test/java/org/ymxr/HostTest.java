package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.dtx.Packager;
import org.junit.jupiter.api.Test;

/**
 * Tests the host player and the host tune (BINARIES.md 7): each field against
 * the bytes at its offset, the parts of a host tune against those of the tune
 * file, and the errors. RigCallsTest plays them.
 */
final class HostTest {

    private static final Path KIT = Path.of("doc/conformance/tunes");
    private static final int FRONT = 276;

    /** The tune files of the kit, without the one of another version. */
    private static List<byte[]> kit() throws IOException {
        List<byte[]> out = new ArrayList<>();
        try (Stream<Path> at = Files.list(KIT)) {
            for (Path one : at.filter(p -> p.toString().endsWith(".ymxr")
                    && !p.endsWith("wrong-version.ymxr")).sorted().toList()) {
                out.add(Files.readAllBytes(one));
            }
        }
        return out;
    }

    private static byte[] tune(String name) throws IOException {
        return Files.readAllBytes(KIT.resolve(name + ".ymxr"));
    }

    private static Sndh.Options options(Sndh.Ticks ticks, boolean link, boolean buffered) {
        return new Sndh.Options("", null, null, false, false, ticks, Sndh.Asked.CHOSEN, link,
                null, Claims.Fill.NONE, false, buffered);
    }

    private static byte[] part(byte[] file, int at, int bytes) {
        return Arrays.copyOfRange(file, at, at + bytes);
    }

    /** A host player has the front, the core, the page area, the room and one
     *  reader, each at the offset in the front. */
    @Test
    void theFieldsOfAPlayerLocateItsParts() throws IOException {
        List<byte[]> tunes = kit();
        Host.Player made = Host.player(tunes, options(Sndh.Ticks.CHOSEN, false, false));
        byte[] file = made.file();
        assertArrayEquals(Host.PLAYER_MAGIC, part(file, Host.MAGIC_AT, 4));
        assertEquals(Host.VERSION, Tune.getWord(file, 16));
        assertEquals(FRONT, Tune.getWord(file, Host.CORE_AT));
        byte[] core = Binaries.carried(made.binary().name());
        assertArrayEquals(part(core, 0, Sndh.CORE_TABLE_AT),
                part(file, FRONT, Sndh.CORE_TABLE_AT), "the core as the build writes it");
        assertArrayEquals(part(core, 40, core.length - 40),
                part(file, FRONT + 40, core.length - 40));
        assertEquals(Host.TABLE_AT, FRONT + Tune.getLong(file, FRONT + Sndh.CORE_TABLE_AT),
                "the core's subtune table is the front's");
        assertEquals(1, Tune.getWord(file, Host.TABLE_AT), "a table of one tune");
        int room = Tune.getLong(file, Host.ROOM_AT);
        int reader = Tune.getLong(file, Host.READER_AT);
        assertEquals(0, room % 4);
        assertEquals(made.room(), Tune.getLong(file, Host.ROOM_BYTES_AT));
        assertEquals(room + made.room(), reader, "the reader follows the room");
        assertEquals(file.length, reader + made.reader(), "the reader is the last part");
        int near = 0;
        int state = 0;
        for (byte[] tune : tunes) {
            byte[] host = Host.tune(tune, Claims.Fill.NONE);
            near = Math.max(near, Tune.getLong(host, Host.TUNE_NEAR_AT));
            state = Math.max(state, Tune.getLong(host, Host.TUNE_HEAD + Bound.STATE_AT));
        }
        assertEquals(near, made.room(), "the room of the largest near part");
        assertEquals(Tune.align(Tune.getWord(core, Sndh.CORE_FIXED_AT) + state),
                Tune.getLong(file, Host.WORK_AT), "the workspace of the largest tune");
        int fixed = Tune.getLong(file, Host.PLAYER_MEMORY_AT);
        assertEquals(Tune.getWord(core, Sndh.CORE_FIXED_AT), fixed, "the player's bytes of it");
        int most = 0;
        for (byte[] tune : tunes) {
            most = Math.max(most, Tune.getLong(Host.tune(tune, Claims.Fill.NONE),
                    Host.TUNE_MEMORY_AT));
        }
        assertEquals(Tune.getLong(file, Host.WORK_AT), fixed + most,
                "the player's bytes and those of the largest tune");
    }

    /** A host tune has three parts: the bound tune without its images, the
     *  packed table of the tune file, and its transformation block, each at a
     *  multiple of 4. Its header has the variant, the unit and the period of
     *  the reader. */
    @Test
    void aHostTuneHasThePartsOfItsTuneFile() throws IOException {
        int blocks = 0;
        for (byte[] file : kit()) {
            TuneFile read = TuneFile.read(file);
            byte[] image = Packager.image(read.packed());
            byte[] host = Host.tune(file, Claims.Fill.NONE);
            assertTrue(Host.tune(host));
            assertFalse(Host.tune(file));
            assertEquals(Host.VERSION, Tune.getWord(host, 4));
            assertEquals(image[Bound.FORMAT_AT + 3], host[Host.TUNE_VARIANT_AT]);
            assertEquals(image[Bound.FORMAT_AT + 18], host[Host.TUNE_UNIT_AT]);
            assertEquals(Tune.getWord(image, Bound.FORMAT_AT + 14),
                    Tune.getWord(host, Host.TUNE_PERIOD_AT));
            int near = Tune.getLong(host, Host.TUNE_NEAR_AT);
            int table = Tune.getLong(host, Host.TUNE_TABLE_AT);
            int block = Tune.getLong(host, Host.TUNE_TRANSFORMATIONS_AT);
            assertEquals(Host.TUNE_HEAD + near, table, "the table follows the near part");
            assertEquals(0, near % 4);
            assertArrayEquals(read.packed(), part(host, table, read.packed().length));
            byte[] transformations = Bound.block(file);
            if (transformations.length == 0) {
                assertEquals(0, block);
            } else {
                blocks++;
                assertEquals(Tune.align(table + read.packed().length), block);
                assertArrayEquals(transformations, part(host, block, transformations.length));
            }
            assertEquals(read.frameRate(), Tune.getWord(host, Host.TUNE_HEAD + 6),
                    "the rate, at 34 of the file");
            assertEquals(Tune.align(Tune.getLong(host, Host.TUNE_HEAD + Bound.STATE_AT)),
                    Tune.getLong(host, Host.TUNE_MEMORY_AT), "the tune's bytes, at 24");
        }
        assertTrue(blocks > 0, "no tune of the kit has a transformation");
    }

    /** If the ticks use absolute addresses, the room is empty. The tool
     *  selects them by default if the room is out of reach. */
    @Test
    void theRoomIsEmptyWhereTheTicksReachEveryAddress() throws IOException {
        Host.Player far = Host.player(kit(), options(Sndh.Ticks.ABSOLUTE, true, false));
        assertEquals(0, far.room());
        assertTrue(far.binary().name().contains("-abs"), far.binary().name());
        List<byte[]> tunes = List.of(tune("voices"));
        assertTrue(Host.player(tunes, options(Sndh.Ticks.CHOSEN, true, false)).room() > 0);
    }

    @Test
    void aLinkedPlayerIsSmallerThanACarriedOne() throws IOException {
        List<byte[]> tunes = List.of(tune("voices"));
        for (boolean buffered : new boolean[] {false, true}) {
            int linked = Host.player(tunes, options(Sndh.Ticks.CHOSEN, true, buffered))
                    .file().length;
            assertTrue(linked < Host.player(tunes, options(Sndh.Ticks.CHOSEN, false, buffered))
                    .file().length);
        }
    }

    /** The message of the error for a player for {@code tunes}. */
    private static String wrong(List<byte[]> tunes, Sndh.Options options) {
        return String.valueOf(assertThrows(IllegalArgumentException.class,
                () -> Host.player(tunes, options)).getMessage());
    }

    /** One reader can only read tables of one variant with one unit. */
    @Test
    void aSetOfTwoReadersIsAnError() throws IOException {
        byte[] dump = Files.readAllBytes(Path.of("ym/test/Synergy Credits.ym"));
        byte[] three = YmToYmxr.convert(dump, List.of(), new Report()).written().file();
        byte[] four = YmToYmxr.convert(dump, List.of("-dtx4"), new Report()).written().file();
        assertEquals("a host player has one reader, of DTX3 at unit 2 here, and tune 2 is DTX4"
                + " at unit 2: pack each tune with the same -dtx and -k",
                wrong(List.of(three, four), options(Sndh.Ticks.CHOSEN, true, false)));
    }

    @Test
    void theErrorsOfAPlayer() throws IOException {
        Sndh.Options plain = options(Sndh.Ticks.CHOSEN, true, false);
        byte[] tune = tune("voices");
        assertTrue(wrong(List.of(), plain).startsWith("no tune files"));
        assertTrue(wrong(List.of(tune, tune("wrong-version")), plain).startsWith("tune 2: "));
        assertEquals(Sndh.BUFFERED_LEAN, wrong(List.of(tune), new Sndh.Options("", null, null,
                false, true, Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true, null,
                Claims.Fill.NONE, false, true)));
    }
}
