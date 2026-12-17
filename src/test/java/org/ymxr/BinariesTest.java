package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.IntUnaryOperator;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.YMXS.Cut;
import org.ymxr.Version12.Effect;
import org.ymxr.Version12.Pair;
import org.ymxs.YMXS.Register;
import org.ymxr.Version12.Row;
import org.ymxs.YMXS.Timer;
import org.ymxr.Version12.Two;

/**
 * The binaries as the build assembled them, and what the
 * tools make of them: each of the sixty-four cores' descriptors and the
 * stub's as BINARIES.md defines them, an SNDH file from the kit's tunes
 * read back tag by tag and part by part, and a program around it.
 */
final class BinariesTest {

    private static final Path TUNES = ConformanceTest.TUNES;

    static byte[] tune(String name) throws IOException {
        return Files.readAllBytes(TUNES.resolve(name + ".ymxr"));
    }

    static String ascii(byte[] bytes, int at, int length) {
        return new String(bytes, at, length, StandardCharsets.ISO_8859_1);
    }

    /** What an exception says, as text. */
    static String said(Throwable wrong) {
        return String.valueOf(wrong.getMessage());
    }

    /** The bytes of a buffered core's ring block before its two slots:
     *  the header, the claims' copies and the arming's fields. */
    static final int RING_BLOCK = 56;

    /** Where a bra.w at {@code at} lands. */
    static int reaches(byte[] bytes, int at) {
        assertEquals(Sndh.BRA_W, Tune.getWord(bytes, at), "a bra.w at " + at);
        return at + 2 + (short) Tune.getWord(bytes, at + 2);
    }

    /** One core's descriptor: YMXS at 12, the two versions, YMXR_FIXED,
     *  the flags word at 22, where the handlers begin at 26, the state
     *  byte in the core, the two offsets it is written with unpatched, and
     *  three entries that reach even addresses in the core. The switches
     *  are those of {@code flags}. */
    private static void assertCore(byte[] core, int flags) throws IOException {
        boolean defer = (flags & Sndh.CORE_DEFER) != 0;
        boolean map = (flags & Sndh.CORE_MAP) != 0;
        assertEquals(0, core.length & 1, "the core is even-sized");
        assertArrayEquals(Sndh.CORE_MAGIC, Arrays.copyOfRange(core, 12, 16));
        assertEquals(1, Tune.getWord(core, 16));
        // Cores without lookups support version 9; lookup cores also
        // support versions 10 and 11 (SPEC.md 3.3.5).
        assertEquals(map ? Tune.CUT : Tune.UNMAPPED, Tune.getWord(core, 18),
                "the bound tune version the core reads");
        assertEquals(PlayerTest.equates(defer, map).get("YMXR_VERSION"), Tune.getWord(core, 18),
                "the version the player reads");
        assertEquals(PlayerTest.equates(defer, map, (flags & Sndh.CORE_MONITOR) != 0)
                        .get("YMXR_FIXED"),
                Tune.getWord(core, 20),
                "the workspace's fixed bytes are the player's");
        assertEquals(flags, Tune.getWord(core, 22), "the flags word");
        // Source reach starts at the first handler for lookup cores, or
        // the core start when field 26 is zero.
        int handlers = Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
        if (map) {
            assertTrue(handlers > reaches(core, 0) && handlers < core.length
                    && (handlers & 1) == 0, "the handlers begin at " + handlers);
        } else {
            assertEquals(0, handlers, "the field at 26 of a core without the lookup");
        }
        int state = Tune.getWord(core, 24);
        assertTrue(state >= Sndh.CORE_DESCRIPTOR && state < core.length,
                "the state byte is at " + state);
        assertEquals(0, Tune.getLong(core, 28));
        assertEquals(0, Tune.getLong(core, 32));
        for (int entry = 0; entry < 12; entry += 4) {
            int to = reaches(core, entry);
            assertTrue(to >= Sndh.CORE_DESCRIPTOR && to < core.length && (to & 1) == 0,
                    "the entry at " + entry + " reaches " + to);
        }
    }

    @Test
    void theCoreMatchesItsDescriptor() throws IOException {
        assertCore(Binaries.core(), Sndh.CORE_PCREL);
    }

    @Test
    void theMonitorCoreIsTheSameCoreWithTheMonitorIn() throws IOException {
        byte[] core = Binaries.core();
        byte[] monitor = Binaries.core(true, false, true);
        assertCore(monitor, Sndh.CORE_MONITOR | Sndh.CORE_PCREL);
        assertTrue(monitor.length > core.length, "the monitor core is " + monitor.length
                + " bytes and the plain core " + core.length);
        assertEquals(Tune.getWord(core, 16), Tune.getWord(monitor, 16),
                "the descriptor's version");
        assertEquals(Tune.getWord(core, 18), Tune.getWord(monitor, 18),
                "the bound tune's version");
        for (int entry = 0; entry < 12; entry += 4) {
            assertEquals(reaches(core, entry), reaches(monitor, entry),
                    "the entry at " + entry);
        }
    }

    @Test
    void eachOfTheNinetySixCoresHasFlagsThatReadItsSwitchesBack()
            throws IOException {
        // The tool selects a core by the switches passed and checks it against
        // the flags word (Sndh.checkCore), so each of the sixty-four settings
        // needs a separate core whose word reads the setting back. Bit 5, the
        // lazy claims of release 0.26.0, is 0 in each (BINARIES.md 2.3).
        Set<String> named = new LinkedHashSet<>();
        for (int at = 0; at < 64; at++) {
            int setting = at & 31 | (at & 32) << 1;
            boolean monitor = (setting & Sndh.CORE_MONITOR) != 0;
            boolean lean = (setting & Sndh.CORE_LEAN) != 0;
            boolean pcrel = (setting & Sndh.CORE_PCREL) != 0;
            boolean defer = (setting & Sndh.CORE_DEFER) != 0;
            boolean map = (setting & Sndh.CORE_MAP) != 0;
            boolean callbacks = (setting & Sndh.CORE_CALLBACKS) != 0;
            byte[] core = Binaries.core(monitor, lean, pcrel, defer, map, callbacks);
            assertCore(core, setting);
            assertEquals(0, Tune.getWord(core, Sndh.CORE_FLAGS_AT) & Sndh.CORE_LAZY,
                    "bit 5 of the flags word");
            Sndh.checkCore(core, monitor, lean, pcrel, defer, map,
                    map ? Tune.VERSION : Sndh.binds(List.of()));
            named.add(Binaries.binary(monitor, lean, pcrel, defer, map, callbacks).name());
            if (callbacks) {
                continue;
            }
            if (!map) {
                assertArrayEquals(core, Binaries.core(monitor, lean, pcrel, defer),
                        "the four switches name the core without the lookup");
                // Without lookup support, report the unsupported bound
                // version before checking feature flags.
                IllegalArgumentException old = assertThrows(IllegalArgumentException.class,
                        () -> Sndh.checkCore(core, monitor, lean, pcrel, defer, true,
                                Tune.VERSION));
                assertEquals("the core reads bound tunes to version 9, and this binds at 10",
                        old.getMessage());
            }
        }
        assertEquals(64, named.size(), "the sixty-four settings are sixty-four binaries: "
                + named);
        assertEquals(99, Binaries.all().size(), "the ninety-six cores, the stubs and the clock");
        List<String> order = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            order.add(binary.name());
        }
        assertEquals(named, new LinkedHashSet<>(order.subList(0, 64)), "the cores");
        for (int i = 0; i < 64; i++) {
            assertEquals(i >= 32, order.get(i).endsWith("-cb.bin"),
                    "the thirty-two without callbacks first: " + order);
            assertEquals(i % 32 >= 16, order.get(i).replace("-cb", "").endsWith("-map.bin"),
                    "the sixteen without the lookup first: " + order);
        }
        // The thirty-two buffered cores follow in the same order, without
        // the lean tick, each flags word the setting and bit 7; each
        // records FRAME_MAX at 36 or past the page area's offset at 40,
        // one for the cores of a setting of the ticks, the deferred start
        // and the lookup; its handlers begin at 26; and its workspace's
        // fixed bytes are those of its plain twin and the ring's block of
        // 56 + 2 FRAME_MAX bytes at least (BINARIES.md 2.2, 5.2).
        int at = 64;
        Map<String, Integer> frames = new HashMap<>();
        for (boolean callbacks : new boolean[] {false, true}) {
        for (boolean map : new boolean[] {false, true}) {
            for (boolean defer : new boolean[] {false, true}) {
                for (boolean pcrel : new boolean[] {true, false}) {
                    for (boolean monitor : new boolean[] {false, true}) {
                        Binaries.Binary binary = Binaries.binary(monitor, false, pcrel, defer,
                                map, callbacks, true);
                        assertEquals(binary.name(), order.get(at++),
                                "the buffered cores: " + order);
                        byte[] core = Binaries.core(monitor, false, pcrel, defer, map,
                                callbacks, true);
                        assertArrayEquals(Sndh.CORE_MAGIC, Arrays.copyOfRange(core, 12, 16));
                        assertEquals((monitor ? Sndh.CORE_MONITOR : 0)
                                | (pcrel ? Sndh.CORE_PCREL : 0)
                                | (defer ? Sndh.CORE_DEFER : 0) | (map ? Sndh.CORE_MAP : 0)
                                | (callbacks ? Sndh.CORE_CALLBACKS : 0) | Sndh.CORE_BUFFERED,
                                Tune.getWord(core, Sndh.CORE_FLAGS_AT), binary.name());
                        int frame = Tune.getWord(core,
                                Sndh.frameAt(Tune.getWord(core, Sndh.CORE_FLAGS_AT)));
                        // the raster monitor's ticks of the frame (2.12)
                        int slot = frame - (monitor ? Sndh.SLOT_MONITOR : 0);
                        assertEquals(frames.computeIfAbsent(pcrel + " " + defer + " " + map,
                                setting -> slot), slot, binary.name());
                        assertEquals(0, frame & 1, binary.name() + ": a slot of " + frame);
                        byte[] plain = Binaries.core(monitor, false, pcrel, defer, map,
                                callbacks);
                        assertTrue(Tune.getWord(core, Sndh.CORE_FIXED_AT)
                                >= Tune.getWord(plain, Sndh.CORE_FIXED_AT) + RING_BLOCK
                                + 2 * frame, binary.name() + ": the ring's block");
                        int handlers = Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
                        assertTrue(handlers > reaches(core, 0) && handlers < core.length
                                && (handlers & 1) == 0, binary.name() + ": the handlers"
                                + " begin at " + handlers);
                    }
                }
            }
        }
        }
        assertEquals(List.of("-dYMXR_PERF=1", "-dYMXR_NEST=0", "-dYMXR_AEOI=1",
                "-dYMXR_PCREL=0", "-dYMXR_DEFER=1", "-dYMXR_MAP=1"),
                Binaries.binary(true, true, false, true, true).defines());
        assertEquals("YMXR_sndh-perf-lean-abs-defer-map.bin",
                Binaries.binary(true, true, false, true, true).name());
    }

    /**
     * Clearing lookup flag bit 4 produces a descriptor error after
     * version validation (BINARIES.md 2.10).
     */
    @Test
    void aCoreWhoseFlagsLackTheLookupIsRejectedForATuneThatMapsAValue() throws IOException {
        byte[] core = Binaries.core(false, false, true, false, true).clone();
        Tune.putWord(core, Sndh.CORE_FLAGS_AT, Sndh.CORE_PCREL);
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.checkCore(core, false, false, true, false, true, Tune.VERSION));
        assertEquals("the core's flags at 22 read 4, and a subtune that maps a value, cuts a"
                + " source or copies from frame needs bit 4 set", wrong.getMessage());
        IllegalArgumentException of = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(core, List.of(fade()), new Sndh.Options("Fade", null, null, false,
                        false)));
        assertEquals(wrong.getMessage(), of.getMessage());
        assertEquals(reported(Files.readString(Path.of("doc", "BINARIES.md")),
                "the core's flags at 22 read F, and a subtune that maps").replace("F", "4"),
                wrong.getMessage());
    }

    @Test
    void theLeanTickIsTheSameBytesOffEitherCore() throws IOException {
        // Both switches belong to the player, so the lean tick uses the
        // same code off the core with the monitor in as off the plain one.
        int off = Binaries.core().length - Binaries.core(false, true, true).length;
        assertEquals(off, Binaries.core(true, false, true).length
                - Binaries.core(true, true, true).length,
                "the lean tick is " + off + " bytes off the plain core");
        assertTrue(off > 0, "the lean core is smaller by " + off + " bytes");
    }

    @Test
    void theRowReadThroughTheProgramCounterIsTheSameBytesOnEitherCore() throws IOException {
        // The third switch belongs to the player as the other two do, so
        // it puts the same code into the core with the monitor in as into
        // the plain one: a place is a word where it was a long and a start
        // does the arithmetic that turns an address into a displacement.
        int on = Binaries.core().length - Binaries.core(false, false, false).length;
        assertEquals(on, Binaries.core(true, false, true).length
                - Binaries.core(true, false, false).length,
                "the row read through the program counter is " + on + " bytes on the core");
        assertTrue(on > 0, "that core is larger by " + on + " bytes");
    }

    @Test
    void theStubMatchesItsDescriptor() {
        byte[] stub = Binaries.stub();
        assertEquals(0, stub.length & 1, "the stub is even-sized");
        int to = reaches(stub, 0);
        assertTrue(to >= Prg.STUB_DESCRIPTOR && to < stub.length, "the stub's bra.w reaches " + to);
        assertArrayEquals(Prg.STUB_MAGIC, Arrays.copyOfRange(stub, 4, 8));
        assertEquals(Prg.STUB_VERSION, Tune.getWord(stub, 8));
    }

    /**
     * The binaries under {@code go/binaries/data} are the ones the classes
     * carry. A Go module fetched by its import path contains the files a
     * commit has in it, so a Go executable embeds those, and a
     * stale one would put another core under a tune.
     */
    @Test
    void theBinariesTheGoTreeCarriesAreTheOnesTheBuildAssembled() throws IOException {
        Path data = Path.of("go/binaries/data");
        for (Binaries.Binary binary : Binaries.all()) {
            Path at = data.resolve(binary.name());
            assertTrue(Files.exists(at), at + " is not there: run mvn process-classes");
            assertArrayEquals(Binaries.carried(binary.name()), Files.readAllBytes(at),
                    binary.name() + " under go/binaries/data is not the one the build"
                            + " assembled");
        }
    }

    /** The Go tree lists the binaries by name, which release/publish.sh
     *  reads, and its list is the build's, in the build's order. */
    @Test
    void theGoTreeListsTheBinariesTheBuildWrites() throws IOException {
        String go = Files.readString(Path.of("go/binaries/binaries.go"));
        Set<String> listed = new LinkedHashSet<>();
        Matcher name = Pattern.compile("YMXR_[A-Za-z0-9_-]*\\.bin").matcher(go);
        while (name.find()) {
            listed.add(name.group());
        }
        List<String> written = new ArrayList<>();
        for (Binaries.Binary binary : Binaries.all()) {
            written.add(binary.name());
        }
        assertEquals(new LinkedHashSet<>(written), listed,
                "go/binaries/binaries.go lists another set of binaries");
        // the list All returns, with the names of its constants
        int at = go.indexOf("var all = []string{");
        assertTrue(at >= 0, "go/binaries/binaries.go has no list of all");
        String all = go.substring(at, go.indexOf('}', at))
                .replace("Core,", "\"" + Binaries.CORE.name() + "\",")
                .replace("MixedStub,", "\"" + Binaries.MIXED_STUB.name() + "\",")
                .replace("Stub,", "\"" + Binaries.STUB.name() + "\",")
                .replace("Clock,", "\"" + Binaries.CLOCK.name() + "\",");
        List<String> order = new ArrayList<>();
        Matcher one = Pattern.compile("\"(YMXR_[A-Za-z0-9_-]*\\.bin)\"").matcher(all);
        while (one.find()) {
            order.add(one.group(1));
        }
        assertEquals(written, order, "go/binaries/binaries.go lists them in another order");
    }

    @Test
    void aBinaryNotCarriedIsSaidSo() {
        IllegalStateException none = assertThrows(IllegalStateException.class,
                () -> Binaries.carried("none.bin"));
        assertTrue(said(none).contains("/org/ymxr/68k/none.bin"), said(none));
    }

    /**
     * The tag block walked from SNDH to HDNS as the tool writes it: the
     * tags in order, each text tag's text, the '##' count, the clock tag
     * and its rate, the FLAG letters after its '~', FRMS's longs, the
     * names, TIME's words, and where the block ends, past HDNS. A zero
     * byte where a tag would begin is a pad, and is at an odd
     * position.
     */
    record Tags(List<String> order, Map<String, String> text, int subtunes, String clock,
                int rate, String flag, int[] frames, List<String> names, int[] seconds,
                int end) {
    }

    static Tags tags(byte[] sndh) {
        assertEquals("SNDH", ascii(sndh, 12, 4));
        List<String> order = new ArrayList<>();
        Map<String, String> text = new HashMap<>();
        int subtunes = -1;
        String clock = "";
        int rate = -1;
        String flag = "";
        int[] frames = new int[0];
        List<String> names = new ArrayList<>();
        int[] seconds = new int[0];
        int at = 16;
        while (true) {
            if (sndh[at] == 0) {
                assertEquals(1, at & 1, "a pad at " + at);
                at++;
                continue;
            }
            String name = ascii(sndh, at, 4);
            if (name.equals("HDNS")) {
                order.add(name);
                at += 4;
                break;
            }
            if (name.startsWith("##")) {
                order.add("##");
                subtunes = Integer.parseInt(name.substring(2));
                at += 4;
                assertEquals(0, sndh[at], "'##' ends in a zero byte");
                at++;
            } else if (name.startsWith("TC") || name.startsWith("!V")) {
                clock = name.substring(0, 2);
                order.add(clock);
                int to = at + 2;
                while (sndh[to] != 0) {
                    to++;
                }
                rate = Integer.parseInt(ascii(sndh, at + 2, to - at - 2));
                at = to + 1;
            } else if (name.equals("FRMS")) {
                order.add(name);
                assertTrue(subtunes >= 0, "'##' comes before FRMS");
                at += 4;
                frames = new int[subtunes];
                for (int i = 0; i < subtunes; i++) {
                    frames[i] = Tune.getLong(sndh, at + 4 * i);
                }
                at += 4 * subtunes;
            } else if (name.equals("TIME")) {
                order.add(name);
                assertTrue(subtunes >= 0, "'##' comes before TIME");
                at += 4;
                seconds = new int[subtunes];
                for (int i = 0; i < subtunes; i++) {
                    seconds[i] = Tune.getWord(sndh, at + 2 * i);
                }
                at += 2 * subtunes;
            } else if (name.equals("!#SN")) {
                order.add(name);
                assertTrue(subtunes >= 0, "'##' comes before !#SN");
                int base = at;
                at += 4 + 2 * subtunes;
                for (int i = 0; i < subtunes; i++) {
                    assertEquals(at, base + Tune.getWord(sndh, base + 4 + 2 * i),
                            "name " + (i + 1) + "'s offset");
                    int to = at;
                    while (sndh[to] != 0) {
                        to++;
                    }
                    names.add(ascii(sndh, at, to - at));
                    at = to + 1;
                }
            } else {
                order.add(name);
                at += 4;
                int to = at;
                while (sndh[to] != 0) {
                    to++;
                }
                String value = ascii(sndh, at, to - at);
                if (name.equals("FLAG")) {
                    assertTrue(value.startsWith("~"), "FLAG reads " + value);
                    flag = value.substring(1);
                } else {
                    text.put(name, value);
                }
                at = to + 1;
            }
        }
        return new Tags(order, text, subtunes, clock, rate, flag, frames, names, seconds, at);
    }

    /** The file's parts past the tags: the core named, the subtune table,
     *  the bound tunes and the workspace, each checked against its place. */
    private static void assertCombined(byte[] core, byte[] sndh, List<byte[]> files, Tags tags)
            throws IOException {
        int header = Sndh.even(tags.end());
        for (int entry = 0; entry < 12; entry += 4) {
            assertEquals(header + entry, reaches(sndh, entry), "the entry at " + entry);
        }
        assertEquals("YMXS", ascii(sndh, header + 12, 4));
        byte[] patched = Arrays.copyOfRange(sndh, header, header + core.length);
        int tableAt = Tune.getLong(patched, Sndh.CORE_TABLE_AT);
        int workAt = Tune.getLong(patched, Sndh.CORE_WORK_AT);
        Tune.putLong(patched, Sndh.CORE_TABLE_AT, 0);
        Tune.putLong(patched, Sndh.CORE_WORK_AT, 0);
        // with the lookup in, the page area's offset at 36 too, and the
        // area between the core and the table (BINARIES.md 2.2, 3.1)
        int pagesAt = 0;
        if ((Tune.getWord(core, Sndh.CORE_FLAGS_AT) & Sndh.CORE_MAP) != 0) {
            pagesAt = Tune.getLong(patched, Sndh.CORE_PAGES_AT);
            Tune.putLong(patched, Sndh.CORE_PAGES_AT, 0);
        }
        assertArrayEquals(core, patched, "the core as assembled, its patched offsets aside");
        assertTrue(pagesAt == 0 || pagesAt == Sndh.even(core.length), "the page area's offset");
        assertTrue(pagesAt == 0 ? tableAt == Sndh.even(core.length)
                : tableAt >= pagesAt + Sndh.PAGE_BYTES + Sndh.PAGE_SPAN,
                "the subtune table past the core and its page area");
        assertEquals(files.size(), Tune.getWord(sndh, header + tableAt));
        // The tunes are between the subtune table and the images, so
        // that a tune's sources are beside the core
        // (68k/player/switches.S, YMXR_PCREL); the tunes that agree on
        // what an image fixes once share one image, so the reader's code
        // appears once for them (DTX abi.md 1, BINARIES.md 2).
        Bound.Set set = Bound.of(files);
        int state = 0;
        int next = tableAt + 2 + 4 * files.size();
        int[] tuneAt = new int[files.size()];
        for (int i = 0; i < files.size(); i++) {
            tuneAt[i] = Tune.getLong(sndh, header + tableAt + 2 + 4 * i);
            assertEquals(0, tuneAt[i] & 1, "subtune " + (i + 1) + " on an even address");
            assertEquals(next, tuneAt[i],
                    "subtune " + (i + 1) + " follows what comes before it");
            next = Sndh.even(tuneAt[i] + set.tunes().get(i).length);
        }
        int[] imageAt = new int[set.images().size()];
        for (int i = 0; i < imageAt.length; i++) {
            next = Tune.align(next);
            imageAt[i] = next;
            next += set.images().get(i).length;
        }
        // the transformation blocks after the images, on a long: each
        // subtune's index reads the transformations of its tune file's
        // block, and its list is the block's, at the furthest end of the
        // index and of those transformations (BINARIES.md 3.1)
        int[] blockAt = new int[files.size()];
        Bound.Transformations laid = Bound.transformations(set.blocks());
        if (laid.bytes().length > 0) {
            next = Tune.align(next);
            for (int i = 0; i < files.size(); i++) {
                if (laid.at()[i] >= 0) {
                    blockAt[i] = next + laid.at()[i];
                    assertIndexes(set.blocks().get(i), sndh, header + blockAt[i],
                            "subtune " + (i + 1) + "'s transformation block");
                }
            }
            next += laid.bytes().length;
        }
        next = Sndh.even(next);
        for (int i = 0; i < files.size(); i++) {
            byte[] bound = set.tunes().get(i).clone();
            // Patch image and optional transformation-block offsets
            // relative to each bound tune.
            Tune.putLong(bound, Bound.IMAGE_AT, imageAt[set.image()[i]] - tuneAt[i]);
            if (blockAt[i] > 0) {
                Tune.putLong(bound, Bound.TRANSFORMATIONS_AT, blockAt[i] - tuneAt[i]);
            }
            assertArrayEquals(bound, Arrays.copyOfRange(sndh, header + tuneAt[i],
                    header + tuneAt[i] + bound.length),
                    "subtune " + (i + 1) + " is its bound tune");
            assertEquals("YMXB", ascii(sndh, header + tuneAt[i], 4));
            state = Math.max(state, Tune.getLong(bound, Bound.STATE_AT));
        }
        assertEquals(next, workAt, "the workspace follows the last image or block");
        int workspace = Tune.align(Tune.getWord(core, Sndh.CORE_FIXED_AT) + state) + 2;
        assertEquals(header + workAt + workspace, sndh.length,
                "the workspace is last, two bytes more than the state needs");
        for (int at = header + workAt; at < sndh.length; at++) {
            assertEquals(0, sndh[at], "a workspace byte at " + at);
        }
    }

    /** That the index at {@code at} of {@code file} reads the
     *  transformations of {@code block}, a tune file's block and its list,
     *  in their order, and that the block's list is at the furthest end of
     *  that index and of each transformation it indexes, the ends compared
     *  unsigned as init compares them (BINARIES.md 1.5 step 6). */
    private static void assertIndexes(byte[] block, byte[] file, int at, String what) {
        int count = Tune.getWord(block, 0);
        assertEquals(count, Tune.getWord(file, at), what + ": the count");
        long furthest = 2 + 4L * count;
        int end = 2 + 4 * count;
        for (int n = 0; n < count; n++) {
            int p = Tune.getLong(block, 2 + 4 * n);
            int length = 2 + Tune.getWord(block, p);
            end = Math.max(end, p + length);
            long offset = Tune.getLong(file, at + 2 + 4 * n) & 0xFFFFFFFFL;
            furthest = Math.max(furthest, offset + length);
            assertTrue(at + offset + length <= file.length,
                    what + ": transformation " + (n + 1) + " past the file");
            int q = at + (int) offset;
            assertArrayEquals(Arrays.copyOfRange(block, p, p + length),
                    Arrays.copyOfRange(file, q, q + length),
                    what + ": transformation " + (n + 1));
        }
        assertTrue(at + furthest + block.length - end <= file.length,
                what + ": the list past the file");
        int list = at + (int) furthest;
        assertArrayEquals(Arrays.copyOfRange(block, end, block.length),
                Arrays.copyOfRange(file, list, list + block.length - end),
                what + ": the list at the furthest end");
    }

    /** A tune file's block of transformations of these entries, the index
     *  and each transformation on a long from the block's first byte
     *  (SPEC.md 3.4.3), then the list. */
    private static byte[] block(byte[] list, int[]... entries) {
        int at = 2 + 4 * entries.length;
        int[] where = new int[entries.length];
        for (int n = 0; n < entries.length; n++) {
            where[n] = Tune.align(at);
            at = where[n] + 2 + entries[n].length;
        }
        byte[] out = new byte[at + list.length];
        Tune.putWord(out, 0, entries.length);
        for (int n = 0; n < entries.length; n++) {
            Tune.putLong(out, 2 + 4 * n, where[n]);
            Tune.putWord(out, where[n], entries[n].length);
            for (int k = 0; k < entries[n].length; k++) {
                out[where[n] + 2 + k] = (byte) entries[n][k];
            }
        }
        System.arraycopy(list, 0, out, at, list.length);
        return out;
    }

    /**
     * Three blocks that share transformations, the first again whole, and a
     * subtune without a block: each transformation two blocks index is
     * stored once, the block whose transformations an earlier block
     * indexes ends on a copy of its shortest, and each list is at the
     * furthest end of its block (BINARIES.md 3.1). The bytes are worked out
     * by hand, and the Go tree's TestTransformations reads the same
     * ones.
     */
    @Test
    void aTransformationTwoBlocksIndexIsStoredOnce() {
        int[] a = {1, 2};
        int[] b = {3, 4, 5};
        int[] c = {9};
        byte[] one = block(HexFormat.of().parseHex("595001000001"), a, b);
        byte[] two = block(HexFormat.of().parseHex("595001000102"), b, c);
        byte[] three = block(HexFormat.of().parseHex("595000"), a);
        List<byte[]> blocks = List.of(one, two, three, one, new byte[0]);
        Bound.Transformations laid = Bound.transformations(blocks);
        assertArrayEquals(HexFormat.of().parseHex(
                "0002000000200000002400000002000000180000002400000001000000240000"
                        + "00020102" + "0003030405" + "595001000001" + "00" + "000109"
                        + "595001000102" + "000000" + "00020102" + "595000"),
                laid.bytes(), "the indexes, then a, b and the first list, c and the"
                        + " second, a again and the third");
        assertArrayEquals(new int[] {0, 12, 24, 0, -1}, laid.at(), "each block's index");
        for (int i = 0; i < 4; i++) {
            assertIndexes(blocks.get(i), laid.bytes(), laid.at()[i], "block " + (i + 1));
        }
        assertArrayEquals(one, Bound.transformations(List.of(one)).bytes(),
                "one block, byte for byte");
    }

    @Test
    void anSndhFileFromTwoTunesReadsBack() throws IOException {
        List<byte[]> files = List.of(tune("chambers"), tune("circus"));
        byte[] sndh = Sndh.of(files, new Sndh.Options("Two of the kit", "Jochen Hippel",
                List.of("Chambers", "Circus"), false, false));
        Tags tags = tags(sndh);
        assertEquals(List.of("TITL", "COMM", "CONV", "##", "TC", "FLAG", "FRMS", "!#SN", "TIME",
                "HDNS"), tags.order());
        assertEquals("TC", tags.clock(), "the set leaves Timer C free");
        Sndh.Options timer = new Sndh.Options("Timer C", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.TIMER_C);
        assertEquals("TC", tags(Sndh.of(files, timer)).clock(), "the explicit override");
        assertEquals("Two of the kit", tags.text().get("TITL"));
        assertEquals("Jochen Hippel", tags.text().get("COMM"));
        assertEquals(Sndh.CONVERTER, tags.text().get("CONV"));
        assertEquals(2, tags.subtunes());
        assertEquals(50, tags.rate());
        assertEquals("y", tags.flag(), "neither tune runs an effect");
        assertArrayEquals(new int[] {0, 0}, tags.frames(), "both tunes repeat");
        assertArrayEquals(new int[] {0, 0}, tags.seconds(), "both tunes repeat");
        assertEquals(List.of("Chambers", "Circus"), tags.names());
        assertCombined(Binaries.core(false, false, true), sndh, files, tags);
    }

    /** The CONV tag is the converter the options name, reduced to $20 to
     *  $7E, and {@link Sndh#CONVERTER} where it is null or blank. */
    @Test
    void theConvTagIsTheConverterNamed() throws IOException {
        List<byte[]> files = List.of(tune("plays-once"));
        for (String[] pair : new String[][] {{"RhYMe 0.8.76", "RhYMe 0.8.76"},
                {"Na\u00efve", "Nave"}, {"  ", Sndh.CONVERTER}, {"", Sndh.CONVERTER}}) {
            Sndh.Options options = new Sndh.Options("Once", null, null, false, false,
                    Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true, pair[0]);
            assertEquals(pair[1], tags(Sndh.of(files, options)).text().get("CONV"), pair[0]);
        }
        Sndh.Options unnamed = new Sndh.Options("Once", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, true);
        assertEquals(Sndh.CONVERTER, tags(Sndh.of(files, unnamed)).text().get("CONV"));
    }

    @Test
    void mixedRatesWriteOneTimerClockAndKeepEachBoundRate() throws IOException {
        byte[] slow = tune("plays-once");
        byte[] fast = slow.clone();
        Tune.putWord(fast, Tune.FRAME_RATE_AT, 60);
        Sndh.Options options = new Sndh.Options("Two rates", null, null, false, false);
        byte[] sndh = Sndh.of(List.of(slow, fast), options);
        Tags tags = tags(sndh);
        assertEquals("TC", tags.clock());
        assertEquals(300, tags.rate());
        assertArrayEquals(new int[] {24, 20}, tags.frames());
        assertArrayEquals(new int[] {1, 1}, tags.seconds());
        int entries = Sndh.even(tags.end());
        assertTrue(Sndh.mixed(sndh, entries));
        int core = Sndh.coreAt(sndh, entries);
        int table = core + Tune.getLong(sndh, core + Sndh.CORE_TABLE_AT);
        assertEquals(50, Tune.getWord(sndh,
                core + Tune.getLong(sndh, table + 2) + Tune.FRAME_RATE_AT));
        assertEquals(60, Tune.getWord(sndh,
                core + Tune.getLong(sndh, table + 6) + Tune.FRAME_RATE_AT));
        byte[] prg = Prg.of(sndh, 4);
        assertEquals(Prg.MIXED_STUB_VERSION, Tune.getWord(prg, Prg.HEADER + Prg.STUB_VERSION_AT));
        assertEquals(0, Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT));
        assertEquals(300, Tune.getWord(prg, Prg.HEADER + Prg.STUB_TICKS_AT));
        assertEquals(core, Tune.getLong(prg, Prg.HEADER + Prg.STUB_CORE_AT));
        assertThrows(IllegalArgumentException.class, () -> Prg.of(sndh, 0, Sndh.Asked.VBL));

        Tune.putWord(fast, Tune.FRAME_RATE_AT, 61);
        Tags fractional = tags(Sndh.of(List.of(slow, fast), options));
        assertEquals(200, fractional.rate());
        assertArrayEquals(new int[] {16, 14}, fractional.frames());
        Tune.putWord(fast, Tune.FRAME_RATE_AT, 250);
        assertEquals(400, tags(Sndh.of(List.of(slow, fast), options)).rate());
        Tune.putWord(fast, Tune.FRAME_RATE_AT, 401);
        assertThrows(IllegalArgumentException.class, () -> Sndh.of(List.of(slow, fast), options));
    }

    @Test
    void aSetWithAnotherRateReservesTimerCForPlayback() throws IOException {
        byte[] slow = tune("plays-once");
        byte[] claims = tune("four-timers");
        Sndh.Options options = new Sndh.Options("Set", null, null, false, false);
        for (List<byte[]> tunes : List.of(List.of(slow, claims), List.of(claims, claims))) {
            IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                    () -> Sndh.of(tunes, options));
            assertEquals("a set with a non-50 Hz subtune needs Timer C for playback"
                    + " and a subtune claims it for an effect", wrong.getMessage());
        }
    }

    @Test
    void aFileWithoutNamesOrComposerHasNeitherTag() throws IOException {
        List<byte[]> files = List.of(tune("plays-once"));
        byte[] sndh = Sndh.of(files, new Sndh.Options("Once", null, null, false, false));
        Tags tags = tags(sndh);
        assertEquals(List.of("TITL", "CONV", "##", "TC", "FLAG", "FRMS", "TIME", "HDNS"),
                tags.order());
        assertEquals(1, tags.subtunes());
        assertCombined(Binaries.core(false, false, true), sndh, files, tags);
    }

    @Test
    void theFramesTagIsTheRowsOfATuneThatPlaysOnce() throws IOException {
        byte[] file = tune("plays-once");
        org.dtx.Table table = TuneFile.read(file).table();
        assertEquals(table.rows(), table.repeat(), "plays-once has RR at R");
        Tags tags = tags(Sndh.of(List.of(file), new Sndh.Options("Once", null, null, false, false)));
        assertArrayEquals(new int[] {table.rows()}, tags.frames());
        assertEquals(4, tags.frames()[0]);
    }

    @Test
    void theTimeTagIsTheSecondsOfATuneThatPlaysOnceRoundedUp() throws IOException {
        byte[] file = tune("plays-once");
        assertEquals(50, TuneFile.read(file).frameRate());
        Tags tags = tags(Sndh.of(List.of(file), new Sndh.Options("Once", null, null, false, false)));
        assertArrayEquals(new int[] {1}, tags.seconds(),
                "4 frames at 50 Hz last under a second, and 0 marks a tune that repeats");
    }

    @Test
    void theSecondsAreRoundedUpAndAtMostAWord() {
        assertEquals(0, Sndh.seconds(0, 50), "a tune that repeats");
        assertEquals(1, Sndh.seconds(1, 50));
        assertEquals(1, Sndh.seconds(50, 50));
        assertEquals(2, Sndh.seconds(51, 50));
        assertEquals(225, Sndh.seconds(225 * 50, 50), "3:45 at 50 Hz");
        assertEquals(1, Sndh.seconds(65535, 65535));
        assertEquals(65535, Sndh.seconds(65535 * 50, 50));
        assertEquals(65535, Sndh.seconds(65535 * 50 + 1, 50), "65,536 seconds, past a word");
        assertEquals(65535, Sndh.seconds(Integer.MAX_VALUE, 1));
        assertEquals(32769, Sndh.seconds(Integer.MAX_VALUE, 65535));
    }

    /**
     * The mapped fixture requires both deferred-start and lookup
     * support (BINARIES.md 2.1).
     */
    @Test
    void aSubtuneThatDefersAndMapsIsOnTheCoreWithBoth() throws IOException {
        List<byte[]> both = List.of(tune("mapped"));
        int switches = Columns.DEFERS | Columns.MAPS;
        assertEquals(switches, both.get(0)[Tune.EFFECTS_AT] & switches);
        byte[] sndh = Sndh.of(both, new Sndh.Options("Both", null, null, false, false));
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_DEFER | Sndh.CORE_MAP,
                Tune.getWord(sndh, Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT));
        assertCombined(Binaries.core(false, false, true, true, true), sndh, both, tags(sndh));
    }

    @Test
    void aRateOfZeroIsRejected() throws IOException {
        byte[] file = tune("plays-once");
        file[Tune.FRAME_RATE_AT] = 0;
        file[Tune.FRAME_RATE_AT + 1] = 0;
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(List.of(file), new Sndh.Options("Zero", null, null, false, false)));
        assertEquals("subtune 1 plays at 0 Hz: an SNDH file records a rate of 1 Hz or more",
                wrong.getMessage());
    }

    @Test
    void theFlagTagListsTheTimersTheSetClaims() throws IOException {
        byte[] file = tune("four-timers");
        Tune.putWord(file, Tune.FRAME_RATE_AT, 50);
        Tags tags = tags(Sndh.of(List.of(file, file),
                new Sndh.Options("Four", null, null, false, false)));
        assertEquals("abcdy", tags.flag());
        assertEquals(50, tags.rate());
        assertEquals(List.of("TITL", "CONV", "##", "!V", "FLAG", "FRMS", "TIME", "HDNS"),
                tags.order(), "the clock tag is where TC would be");
        // effects 0 to 3 run Timers A, D, B and C
        assertEquals("~ay", Sndh.flag(Sndh.claims(1)));
        assertEquals("~dy", Sndh.flag(Sndh.claims(2)));
        assertEquals("~by", Sndh.flag(Sndh.claims(4)));
        assertEquals("~cy", Sndh.flag(Sndh.claims(8)));
        assertEquals("~y", Sndh.flag(Sndh.claims(0)));
    }

    @Test
    void theClockTagIsTheVblWhereTheSetClaimsTimerC() throws IOException {
        Sndh.Options options = new Sndh.Options("Clock", null, null, false, false);
        Tags free = tags(Sndh.of(List.of(tune("chambers")), options));
        assertEquals("TC", free.clock(), "a set that leaves Timer C free plays from it");
        assertEquals("y", free.flag());
        Tags claimed = tags(Sndh.of(List.of(tune("four-timers")), options));
        assertEquals("!V", claimed.clock(), "a host cannot call play from a claimed timer");
        assertEquals("abcdy", claimed.flag());
        assertEquals(60, claimed.rate(), "the clock tag has the rate either way");
        assertEquals("TC50", Sndh.clock(Sndh.claims(0), 50, Sndh.Asked.CHOSEN));
        assertEquals("TC50", Sndh.clock(Sndh.claims(1 | 2 | 4), 50, Sndh.Asked.CHOSEN),
                "Timers A, D and B");
        assertEquals("!V50", Sndh.clock(Sndh.claims(8), 50, Sndh.Asked.CHOSEN),
                "effect 3 runs Timer C");
        assertEquals("!V50", Sndh.clock(Sndh.claims(0), 50, Sndh.Asked.VBL),
                "the VBL asked for");
        assertEquals("TC50", Sndh.clock(Sndh.claims(0), 50, Sndh.Asked.TIMER_C),
                "Timer C asked for");
        IllegalArgumentException both = assertThrows(IllegalArgumentException.class,
                () -> Sndh.clock(Sndh.claims(8), 50, Sndh.Asked.TIMER_C));
        assertEquals("the set claims Timer C and the clock asked for is Timer C: the"
                + " player's handler has that timer", both.getMessage());
    }

    /**
     * The version a document reports is the version a tool writes: the
     * stub's descriptor (BINARIES.md 4.5) and the core's (2.10), each
     * driven with a binary of another version and read against the row
     * of its table. 0.4.11 took the stub to version 2 in 4.2 and left
     * 4.5 reading 1, which a reader of the kit found and this reads.
     */
    @Test
    void theVersionsTheDocumentsReportAreTheOnesWritten() throws IOException {
        String binaries = Files.readString(Path.of("doc", "BINARIES.md"));
        byte[] files = tune("plays-once");
        byte[] stub = Binaries.stub().clone();
        Tune.putWord(stub, Prg.STUB_VERSION_AT, 9);
        byte[] sndh = Sndh.of(List.of(files), new Sndh.Options("Once", null, null, false, false));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Prg.of(stub, sndh, 0));
        assertEquals(reported(binaries, "the stub's descriptor is version").replace("V", "9"),
                wrong.getMessage());
        byte[] core = Binaries.core(false, false, true).clone();
        Tune.putWord(core, 16, 9);
        IllegalArgumentException old = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(core, List.of(files),
                        new Sndh.Options("Once", null, null, false, false)));
        assertEquals(reported(binaries, "the core's descriptor is version").replace("V", "9"),
                old.getMessage());
    }

    /** The line a table of the document reports, opening with those
     *  words: the one code span of a row that begins so. */
    private static String reported(String document, String opens) {
        Matcher said = Pattern.compile("`(" + Pattern.quote(opens) + "[^`]*)`").matcher(document);
        assertTrue(said.find(), "the document reports no line opening \"" + opens + "\"");
        return said.group(1);
    }

    @Test
    void theFrameTimerTicksEvenlyAtEachRate() throws IOException {
        double most = 0;
        // 2,457,600 / 64 / 256 is 150, a row every third tick at 50 Hz,
        // and / 64 / 160 is 240, a row every fourth at 60
        assertEquals(new Prg.Timer(5, 256, 150), Prg.timer(50));
        assertEquals(new Prg.Timer(5, 160, 240), Prg.timer(60));
        assertEquals(new Prg.Timer(5, 192, 200), Prg.timer(200), "a row a tick");
        assertEquals(new Prg.Timer(5, 256, 150), Prg.timer(25), "a row every sixth");
        // the MFP counts no multiple of 56 or of 88 up to 400
        assertEquals(new Prg.Timer(5, 98, 392), Prg.timer(56), "a row every seventh");
        assertEquals(new Prg.Timer(5, 218, 176), Prg.timer(88), "a row every second");
        assertEquals(27904, Prg.length(Prg.timer(88), 88));
        assertEquals(new Prg.Timer(3, 256, 600), Prg.timer(600), "a row a tick above 400");
        for (int rate = 1; rate <= 400; rate++) {
            Prg.Timer timer = Prg.timer(rate);
            assertTrue(timer.count() >= 1 && timer.count() <= 256, rate + ": " + timer);
            assertTrue(timer.prescaler() >= 1 && timer.prescaler() <= 7, rate + ": " + timer);
            assertTrue(timer.ticks() <= Prg.MOST_TICKS && timer.ticks() % rate == 0,
                    rate + ": " + timer.ticks() + " ticks is no multiple of the rate");
            long off = Math.abs((long) Prg.length(timer, rate) * rate - Prg.MFP_CLOCK);
            assertTrue(off * 10000 <= 41L * Prg.MFP_CLOCK, rate + ": " + timer);
            assertEquals(off == 0, Prg.exact(timer), rate + ": " + timer);
            most = Math.max(most, 100.0 * off / Prg.MFP_CLOCK);
        }
        String said = Files.readString(Path.of("doc", "BINARIES.md")).replaceAll("\\s+", " ");
        assertTrue(said.contains("R = 88 is the divisor 64, the count 218 and a row every second"
                + " tick, a frame of 27,904 MFP cycles and 88.07 rows a second."), "88 Hz");
        assertEquals("88.07", String.format(Locale.ROOT, "%.2f", Prg.MFP_CLOCK / 27904.0));
        assertTrue(said.contains("At each rate of 1 to 400 the frame is within "
                + String.format(Locale.ROOT, "%.2f", Math.ceil(most * 100) / 100)
                + "% of 2,457,600 / R."), "the furthest frame: " + most);
    }

    @Test
    void theProgramCarriesTheTimerItsRateAsksFor() throws IOException {
        byte[] sndh = Sndh.of(List.of(tune("plays-once")),
                new Sndh.Options("Once", null, null, false, false));
        byte[] prg = Prg.of(sndh, 0);
        assertEquals(5, Tune.getWord(prg, 28 + Prg.STUB_PRESCALER_AT), "the divisor 64");
        assertEquals(0, Tune.getWord(prg, 28 + Prg.STUB_COUNT_AT), "256, as the MFP reads it");
        assertEquals(150, Tune.getWord(prg, 28 + Prg.STUB_TICKS_AT), "a row every third");
        assertEquals(50, Tune.getWord(prg, 28 + Prg.STUB_RATE_AT));
    }

    @Test
    void theMonitorsVblIsAskedAwayByTimerC() throws IOException {
        List<byte[]> files = List.of(tune("chambers"));
        Sndh.Options watched = new Sndh.Options("Watched", null, null, true, false);
        assertEquals("!V", tags(Sndh.of(files, watched)).clock(), "-perf names the VBL");
        Sndh.Options asked = new Sndh.Options("Watched", null, null, true, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.TIMER_C);
        assertEquals("TC", tags(Sndh.of(files, asked)).clock(), "-tc names Timer C over it");
        assertEquals(0, Tune.getWord(Prg.of(Sndh.of(files, asked), 0), 28 + Prg.STUB_FLAGS_AT),
                "and the program plays from Timer C");
    }

    @Test
    void moreSubtunesThanTheCountNumbersAreRejected() throws IOException {
        List<byte[]> files = Collections.nCopies(Sndh.MAX_SUBTUNES + 1, tune("circus"));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(files, new Sndh.Options("Many", null, null, false, false)));
        assertTrue(said(wrong).contains("99"), said(wrong));
        assertEquals(99, tags(Sndh.of(files.subList(0, Sndh.MAX_SUBTUNES),
                new Sndh.Options("Many", null, null, false, false))).subtunes());
    }

    @Test
    void aTuneOfAnotherVersionIsRejected() throws IOException {
        List<byte[]> files = List.of(tune("chambers"), tune("wrong-version"));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(files, new Sndh.Options("Wrong", null, null, false, false)));
        assertEquals("subtune 2: version " + ConformanceTest.WRONG_VERSION
                + " is not " + Tune.READS,
                wrong.getMessage());
    }

    @Test
    void aProgramIsTheHeaderTheStubTheFileAndAZeroLong() throws IOException {
        List<byte[]> files = List.of(tune("chambers"), tune("circus"));
        byte[] sndh = Sndh.of(files, new Sndh.Options("Two of the kit", null, null, false, false));
        byte[] stub = Binaries.stub();
        byte[] prg = Prg.of(sndh, 0);
        assertEquals(28 + stub.length + sndh.length + 4, prg.length);
        assertEquals(0x601A, Tune.getWord(prg, 0));
        assertEquals(stub.length + sndh.length, Tune.getLong(prg, 2), "the text");
        for (int at = 6; at < 26; at += 4) {
            assertEquals(0, Tune.getLong(prg, at), "the long at " + at);
        }
        assertEquals(0, Tune.getWord(prg, 26), "absflag");
        byte[] patched = Arrays.copyOfRange(prg, 28, 28 + stub.length);
        assertEquals("YMXT", ascii(patched, 4, 4));
        assertEquals(2, Tune.getWord(patched, Prg.STUB_SUBTUNES_AT));
        assertEquals(0, Tune.getWord(patched, Prg.STUB_FLAGS_AT),
                "the set leaves Timer C free");
        assertEquals(50, Tune.getWord(patched, Prg.STUB_RATE_AT));
        assertEquals(0, Tune.getLong(patched, Prg.STUB_ROWS_AT));
        int core = Tune.getLong(patched, Prg.STUB_CORE_AT);
        assertEquals(Sndh.even(tags(sndh).end()), core, "the core's offset");
        assertEquals("YMXS", ascii(sndh, core + 12, 4));
        // the stub as assembled, its descriptor aside
        Arrays.fill(patched, Prg.STUB_SUBTUNES_AT, Prg.STUB_DESCRIPTOR, (byte) 0);
        byte[] plain = stub.clone();
        Arrays.fill(plain, Prg.STUB_SUBTUNES_AT, Prg.STUB_DESCRIPTOR, (byte) 0);
        assertArrayEquals(plain, patched);
        assertArrayEquals(sndh, Arrays.copyOfRange(prg, 28 + stub.length,
                28 + stub.length + sndh.length), "the SNDH file follows the stub");
        assertEquals(0, Tune.getLong(prg, prg.length - 4), "the relocation table");

        byte[] counted = Prg.of(sndh, 2000);
        assertEquals(2000, Tune.getLong(counted, 28 + Prg.STUB_ROWS_AT));
        assertEquals(0, Tune.getWord(counted, 28 + Prg.STUB_FLAGS_AT),
                "the row limit leaves the clock flag as it is");
    }

    @Test
    void theMonitorInTheCoreNamesTheVbl() throws IOException {
        // The monitor paints one frame of calls, which reads against the
        // raster only where the tick comes from the VBL.
        List<byte[]> files = List.of(tune("chambers"));
        byte[] plain = Sndh.of(files, new Sndh.Options("Plain", null, null, false, false));
        byte[] watched = Sndh.of(files, new Sndh.Options("Watched", null, null, true, false));
        // the core under a file written unasked reads a row through the
        // program counter (Sndh.Ticks)
        assertCombined(Binaries.core(false, false, true), plain, files, tags(plain));
        assertCombined(Binaries.core(true, false, true), watched, files, tags(watched));
        assertEquals("TC", tags(plain).clock(), "a set that leaves Timer C free plays from it");
        assertEquals("!V", tags(watched).clock(), "-perf names the VBL");
        assertEquals(0, Tune.getWord(Prg.of(plain, 0), 28 + Prg.STUB_FLAGS_AT),
                "a file naming Timer C sets no flag");
        assertEquals(Prg.FLAG_VBL, Tune.getWord(Prg.of(watched, 0), 28 + Prg.STUB_FLAGS_AT),
                "the program follows the clock the file names");
    }

    @Test
    void aFileUsesTheCoreTheThreeSwitchesSelect() throws IOException {
        // The failure this covers: a file asked for the monitor and the
        // lean tick used the monitor's core, whose flags record no
        // the lean tick, and checkCore rejected it.
        List<byte[]> files = List.of(tune("chambers"));
        for (int setting = 0; setting < 8; setting++) {
            boolean monitor = (setting & Sndh.CORE_MONITOR) != 0;
            boolean lean = (setting & Sndh.CORE_LEAN) != 0;
            boolean pcrel = (setting & Sndh.CORE_PCREL) != 0;
            byte[] sndh = Sndh.of(files, new Sndh.Options("Both", null, null, monitor, lean,
                    pcrel ? Sndh.Ticks.PCREL : Sndh.Ticks.ABSOLUTE));
            assertEquals(setting, Tune.getWord(sndh,
                    Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                    "the file's core reads back the switches asked for");
            assertCombined(Binaries.core(monitor, lean, pcrel), sndh, files, tags(sndh));
            assertEquals(monitor ? Prg.FLAG_VBL : 0,
                    Tune.getWord(Prg.of(sndh, 0), 28 + Prg.STUB_FLAGS_AT),
                    "-perf alone of the three sets a stub flag, the VBL it names");
        }
    }

    @Test
    void aFileWithASubtuneThatDefersAStartUsesTheCoreWithTheDeferredStartIn()
            throws IOException {
        // A core without the deferred start is smaller and init returns -1
        // for a tune that defers a start (BINARIES.md 2.1), so a file uses
        // the larger core only where a subtune's effects byte sets bit 4.
        List<byte[]> plain = List.of(tune("chambers"));
        List<byte[]> deferring = List.of(tune("chambers"), tune("deferred"));
        assertEquals(0, tune("chambers")[Tune.EFFECTS_AT] & Columns.DEFERS);
        assertEquals(Columns.DEFERS, tune("deferred")[Tune.EFFECTS_AT] & Columns.DEFERS);
        for (int setting = 0; setting < 8; setting++) {
            boolean monitor = (setting & Sndh.CORE_MONITOR) != 0;
            boolean lean = (setting & Sndh.CORE_LEAN) != 0;
            boolean pcrel = (setting & Sndh.CORE_PCREL) != 0;
            Sndh.Options options = new Sndh.Options("Deferred", null, null, monitor, lean,
                    pcrel ? Sndh.Ticks.PCREL : Sndh.Ticks.ABSOLUTE);
            for (List<byte[]> files : List.of(plain, deferring)) {
                boolean defer = files == deferring;
                byte[] sndh = Sndh.of(files, options);
                assertEquals(setting | (defer ? Sndh.CORE_DEFER : 0), Tune.getWord(sndh,
                        Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                        "bit 3 of the file's flags where a subtune defers a start");
                assertCombined(Binaries.core(monitor, lean, pcrel, defer), sndh, files,
                        tags(sndh));
            }
            byte[] without = Binaries.core(monitor, lean, pcrel);
            IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                    () -> Sndh.of(without, deferring, options));
            assertTrue(said(wrong).contains("flags at " + Sndh.CORE_FLAGS_AT)
                    && said(wrong).contains("needs bit 3 set"), said(wrong));
        }
        Matcher larger = Pattern.compile("a core with it is ([\\d,]+) bytes larger")
                .matcher(String.join(" ", Files.readString(Path.of("doc/BINARIES.md"))
                        .split("\\s+")));
        assertTrue(larger.find(), "BINARIES.md 2.1 has no size of the deferred start");
        assertEquals(Integer.parseInt(larger.group(1).replace(",", "")),
                Binaries.core(false, false, true, true).length
                        - Binaries.core(false, false, true).length,
                "the bytes the deferred start adds to the plain core, as BINARIES.md 2.1"
                        + " reads them");
    }

    /**
     * Select lookup support only when a subtune sets effects bit 5.
     * Select deferred support independently from bit 4. Explicitly
     * supplied cores without lookup support report the unsupported
     * version before flags (BINARIES.md 2.1, 2.10).
     */
    @Test
    void aFileWithASubtuneThatMapsAValueUsesTheCoreWithTheLookupIn() throws IOException {
        byte[] fade = fade();
        int switches = Columns.MAPS | Columns.DEFERS;
        assertEquals(Columns.MAPS, fade[Tune.EFFECTS_AT] & switches);
        assertEquals(Columns.DEFERS, tune("deferred")[Tune.EFFECTS_AT] & switches);
        List<List<byte[]>> sets = List.of(List.of(tune("chambers")),
                List.of(tune("chambers"), fade), List.of(tune("deferred"), fade));
        for (int setting = 0; setting < 8; setting++) {
            boolean monitor = (setting & Sndh.CORE_MONITOR) != 0;
            boolean lean = (setting & Sndh.CORE_LEAN) != 0;
            boolean pcrel = (setting & Sndh.CORE_PCREL) != 0;
            Sndh.Options options = new Sndh.Options("Mapped", null, null, monitor, lean,
                    pcrel ? Sndh.Ticks.PCREL : Sndh.Ticks.ABSOLUTE);
            for (List<byte[]> files : sets) {
                int effects = 0;
                for (byte[] file : files) {
                    effects |= file[Tune.EFFECTS_AT];
                }
                boolean defer = (effects & Columns.DEFERS) != 0;
                boolean map = (effects & (Columns.MAPS | Columns.CUTS)) != 0;
                byte[] sndh = Sndh.of(files, options);
                assertEquals(setting | (defer ? Sndh.CORE_DEFER : 0) | (map ? Sndh.CORE_MAP : 0),
                        Tune.getWord(sndh, Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                        "bit 4 of the file's flags where a subtune maps a value or cuts a"
                                + " source");
                assertCombined(Binaries.core(monitor, lean, pcrel, defer, map), sndh, files,
                        tags(sndh));
            }
            for (boolean defer : new boolean[] {false, true}) {
                byte[] without = Binaries.core(monitor, lean, pcrel, defer);
                IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                        () -> Sndh.of(without, List.of(fade), options));
                assertEquals("the core reads bound tunes to version 9, and this binds at 10",
                        wrong.getMessage());
            }
        }
        String binaries = String.join(" ", Files.readString(Path.of("doc/BINARIES.md"))
                .split("\\s+"));
        Matcher larger = Pattern.compile("`YMXR_sndh-map\\.bin` is ([\\d,]+) bytes larger than"
                + " `YMXR_sndh\\.bin`").matcher(binaries);
        assertTrue(larger.find(), "BINARIES.md 2.1 has no size of the lookup");
        assertEquals(Integer.parseInt(larger.group(1).replace(",", "")),
                Binaries.core(false, false, true, false, true).length
                        - Binaries.core(false, false, true).length,
                "the bytes the lookup adds to the plain core, as BINARIES.md 2.1 reads them");
        Matcher words = Pattern.compile("`YMXR_sndh-map\\.bin` reads (\\d+), and"
                + " `YMXR_sndh-defer-map\\.bin` (\\d+)").matcher(binaries);
        assertTrue(words.find(), "BINARIES.md 2.1 has no flags word of the lookup");
        assertEquals(Integer.parseInt(words.group(1)), Tune.getWord(
                Binaries.core(false, false, true, false, true), Sndh.CORE_FLAGS_AT));
        assertEquals(Integer.parseInt(words.group(2)), Tune.getWord(
                Binaries.core(false, false, true, true, true), Sndh.CORE_FLAGS_AT));
    }

    /** A buffered twin: the sizes and flags words BINARIES.md 2.1 reads. */
    @Test
    void aBufferedTwinIsTheSizeTheDocumentReads() throws IOException {
        String binaries = String.join(" ", Files.readString(Path.of("doc/BINARIES.md"))
                .split("\\s+"));
        Matcher flags = Pattern.compile("`YMXR_sndh-buf\\.bin` reads (\\d+), and"
                + " `YMXR_sndh-perf-abs-defer-map-cb-buf\\.bin` (\\d+)\\.").matcher(binaries);
        assertTrue(flags.find(), "BINARIES.md 2.1 has no flags word of a buffered core");
        Matcher sizes = Pattern.compile("`YMXR_sndh-buf\\.bin` is ([\\d,]+) bytes larger than"
                + " `YMXR_sndh\\.bin`, and `YMXR_sndh-defer-map-buf\\.bin` ([\\d,]+) bytes"
                + " larger than `YMXR_sndh-defer-map\\.bin`").matcher(binaries);
        assertTrue(sizes.find(), "BINARIES.md 2.1 has no size of a buffered core");
        byte[] plain = Binaries.core(false, false, true, false, false, false, false);
        byte[] twin = Binaries.core(false, false, true, false, false, false, true);
        byte[] both = Binaries.core(false, false, true, true, true, false, false);
        byte[] bothTwin = Binaries.core(false, false, true, true, true, false, true);
        byte[] all = Binaries.core(true, false, false, true, true, true, true);
        assertEquals(Integer.parseInt(flags.group(1)), Tune.getWord(twin, Sndh.CORE_FLAGS_AT));
        assertEquals(Integer.parseInt(flags.group(2)), Tune.getWord(all, Sndh.CORE_FLAGS_AT));
        assertEquals(Integer.parseInt(sizes.group(1).replace(",", "")),
                twin.length - plain.length, "the bytes the ring adds to the plain core");
        assertEquals(Integer.parseInt(sizes.group(2).replace(",", "")),
                bothTwin.length - both.length,
                "the bytes the ring adds to the core with the deferred start and the lookup");

        // 2.2: the ring's block and the workspace of each setting of the
        // ticks, the deferred start and the lookup, then FRAME_MAX
        String fixed = rowOf(binaries, "| 20 | 2 | `YMXR_FIXED`");
        List<Integer> measured = new ArrayList<>(List.of(RING_BLOCK));
        List<Integer> frames = new ArrayList<>();
        boolean[][] settings = {{true, false, false}, {true, true, false}, {true, false, true},
            {false, false, true}, {true, true, true}, {false, true, true}};
        for (boolean[] s : settings) {
            byte[] core = Binaries.core(false, false, s[0], s[1], s[2], false, true);
            measured.add(Tune.getWord(core, Sndh.CORE_FIXED_AT));
            frames.add(Tune.getWord(core, Sndh.frameAt(Tune.getWord(core, Sndh.CORE_FLAGS_AT))));
        }
        // what the raster monitor adds to the workspace, without the ring and
        // with it, and to FRAME_MAX
        measured.add(Tune.getWord(Binaries.core(true, false, true, false, false, false, false),
                Sndh.CORE_FIXED_AT) - Tune.getWord(plain, Sndh.CORE_FIXED_AT));
        byte[] watched = Binaries.core(true, false, true, false, false, false, true);
        measured.add(Tune.getWord(watched, Sndh.CORE_FIXED_AT)
                - Tune.getWord(twin, Sndh.CORE_FIXED_AT));
        int slot = Tune.getWord(watched, Sndh.frameAt(Tune.getWord(watched, Sndh.CORE_FLAGS_AT)))
                - frames.get(0);
        assertEquals(Sndh.SLOT_MONITOR, slot);
        for (boolean defer : new boolean[] {false, true}) {
            byte[] pcrel = Binaries.core(false, false, true, defer, false, false, true);
            byte[] abs = Binaries.core(false, false, false, defer, false, false, true);
            assertEquals(Tune.getWord(pcrel, Sndh.CORE_FIXED_AT),
                    Tune.getWord(abs, Sndh.CORE_FIXED_AT),
                    "the workspace of a buffered core without the lookup, either ticks");
        }
        assertEquals(measured, figures(fixed.substring(fixed.indexOf("In a buffered core"))),
                "BINARIES.md 2.2: the ring's block, and the workspace of a buffered core");
        assertEquals(List.of(frames.get(0), frames.get(1), slot),
                figures(rowOf(binaries, "| 36 | 2 | in a buffered core without the lookup")),
                "BINARIES.md 2.2: FRAME_MAX without the lookup");
        assertEquals(List.of(frames.get(2), frames.get(3), frames.get(4), frames.get(5), slot),
                figures(rowOf(binaries, "| 40 | 2 | in a buffered core with the lookup in")),
                "BINARIES.md 2.2: FRAME_MAX with the lookup in");
        assertEquals(RING_BLOCK, Objects.requireNonNull(PlayerTest.equates().get("BF_RING")),
                "the ring's block before its two slots");
        Matcher host = Pattern.compile("by the player's switches and ([\\d,]+) to ([\\d,]+) in a"
                + " buffered core").matcher(binaries);
        assertTrue(host.find(), "BINARIES.md 5.2 has no workspace of a buffered core");
        List<Integer> workspaces = measured.subList(1, 1 + settings.length);
        assertEquals(List.of(Collections.min(workspaces), Collections.max(workspaces)),
                List.of(Integer.parseInt(host.group(1).replace(",", "")),
                        Integer.parseInt(host.group(2).replace(",", ""))),
                "BINARIES.md 5.2: the least and the most workspace of a buffered core");
    }

    /** The text of the row of a document that begins with head, its
     *  lines joined. */
    private static String rowOf(String text, String head) {
        int at = text.indexOf(head);
        assertTrue(at >= 0, "BINARIES.md has a row " + head);
        int end = text.indexOf(" |", at + head.length());
        return text.substring(at + head.length(), end);
    }

    /** The figures of a text, in order, each read with its commas, and a
     *  section cited in parentheses left out. */
    private static List<Integer> figures(String text) {
        List<Integer> out = new ArrayList<>();
        Matcher figure = Pattern.compile("\\d[\\d,]*\\d|\\d")
                .matcher(text.replaceAll("\\([^)]*\\)", ""));
        while (figure.find()) {
            out.add(Integer.parseInt(figure.group().replace(",", "")));
        }
        return out;
    }

    /**
     * A twin with callbacks: the sizes and the reach BINARIES.md 2.1
     * reads, the core -callbacks selects, and the error for a core handed
     * over without bit 6 (2.10).
     */
    @Test
    void aTwinWithCallbacksIsTheSizeTheDocumentReads() throws IOException {
        String binaries = String.join(" ", Files.readString(Path.of("doc/BINARIES.md"))
                .split("\\s+"));
        Matcher sizes = Pattern.compile("`YMXR_sndh-cb\\.bin` is ([\\d,]+) bytes larger than"
                + " `YMXR_sndh\\.bin`, and `YMXR_sndh-map-cb\\.bin` ([\\d,]+) bytes larger than"
                + " `YMXR_sndh-map\\.bin`.*? ([\\d,]+) bytes less in `YMXR_sndh-map-cb\\.bin`")
                .matcher(binaries);
        assertTrue(sizes.find(), "BINARIES.md 2.1 has no size of the callbacks");
        byte[] plain = Binaries.core(false, false, true, false, false);
        byte[] twin = Binaries.core(false, false, true, false, false, true);
        byte[] map = Binaries.core(false, false, true, false, true);
        byte[] mapTwin = Binaries.core(false, false, true, false, true, true);
        assertEquals(Integer.parseInt(sizes.group(1).replace(",", "")),
                twin.length - plain.length, "the bytes the callbacks add to the plain core");
        assertEquals(Integer.parseInt(sizes.group(2).replace(",", "")),
                mapTwin.length - map.length, "the bytes the callbacks add to the lookup core");
        assertEquals(Integer.parseInt(sizes.group(3).replace(",", "")),
                (mapTwin.length - Tune.getWord(mapTwin, Sndh.CORE_HANDLERS_AT))
                        - (map.length - Tune.getWord(map, Sndh.CORE_HANDLERS_AT)),
                "the reach the lookup core loses to the callbacks");
        assertEquals("YMXR_sndh-perf-lean-abs-defer-map-cb.bin",
                Binaries.binary(true, true, false, true, true, true).name());
        assertTrue(Binaries.binary(false, false, true, false, false, true).defines()
                .contains("-dYMXR_CALLBACKS=1"));
        byte[] fade = fade();
        byte[] with = Sndh.of(List.of(fade), new Sndh.Options("t", null, null, false, false,
                Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, false, null, Claims.Fill.NONE, true));
        int at = Sndh.coreAt(with, Sndh.even(Tune.getWord(with, 2) + 2));
        assertEquals(Sndh.CORE_CALLBACKS, Tune.getWord(with, at + Sndh.CORE_FLAGS_AT)
                & Sndh.CORE_CALLBACKS, "-callbacks selects the twin");
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(map, List.of(fade), new Sndh.Options("t", null, null, false,
                        false, Sndh.Ticks.CHOSEN, Sndh.Asked.CHOSEN, false, null,
                        Claims.Fill.NONE, true)));
        assertEquals("the core's flags at 22 read 20, and the callbacks asked for need bit 6"
                + " set", wrong.getMessage());
    }

    /**
     * Measure lookup source reach from the first handler at descriptor
     * field 26. The shorter fixture fits that displacement; the longer
     * one requires absolute reads, and -pcrel reports the
     * handler-relative reach error (BINARIES.md 2.1).
     */
    @Test
    void aFileOnTheCoreWithTheLookupIsMeasuredFromItsFirstHandler() throws IOException {
        byte[] core = Binaries.core(false, false, true, false, true);
        int handlers = Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
        Bound.Set set = Bound.of(List.of(fade()));
        int end = Sndh.even(core.length) + 2 + 4 + set.tunes().get(0).length;
        assertEquals(end - handlers, Sndh.tunesEnd(core, set, new byte[0]),
                "the tunes end counted from the first handler");
        byte[] plain = Binaries.core();
        assertEquals(Sndh.even(plain.length) + 2 + 4 + set.tunes().get(0).length,
                Sndh.tunesEnd(plain, set, new byte[0]), "and from the first byte, at 0");
        Sndh.Options chosen = new Sndh.Options("Long", null, null, false, false);
        Sndh.Options asked = new Sndh.Options("Long", null, null, false, false,
                Sndh.Ticks.PCREL);
        List<byte[]> within = List.of(longMapped(20000));
        Bound.Set near = Bound.of(within);
        assertTrue(Sndh.tunesEnd(core, near, new byte[0]) + handlers > Sndh.PCREL_REACH
                && Sndh.tunesEnd(core, near, new byte[0]) <= Sndh.PCREL_REACH,
                "20,000 rows end past the reach from the first byte and within it from"
                        + " the first handler");
        byte[] sndh = Sndh.of(within, chosen);
        assertEquals(Sndh.CORE_PCREL | Sndh.CORE_MAP, Tune.getWord(sndh,
                Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                "the core that reads a row through the program counter");
        assertCombined(core, sndh, within, tags(sndh));
        List<byte[]> past = List.of(longMapped(30000));
        sndh = Sndh.of(past, chosen);
        assertEquals(Sndh.CORE_MAP, Tune.getWord(sndh,
                Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                "the core that reads an address");
        assertCombined(Binaries.core(false, false, false, false, true), sndh, past, tags(sndh));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(past, asked));
        int last = Sndh.tunesEnd(core, Bound.of(past), new byte[0]);
        assertEquals("the tunes end " + last + " bytes past the core's first handler, at "
                + handlers + ", and a tick that reads a row through the program counter"
                + " reaches " + Sndh.PCREL_REACH, wrong.getMessage());
        assertEquals(reported(Files.readString(Path.of("doc", "BINARIES.md")),
                "the tunes end B bytes past the core's first handler")
                .replace("B", String.valueOf(last)).replace("F", String.valueOf(handlers)),
                wrong.getMessage());
    }

    /**
     * The handler of a target of a sync reads a source's row in its head,
     * and the heads come before the general handlers (68k/player/ticks.S,
     * TICKW). Sources that end past the reach of the first head and within
     * that of the general handler of effect 0 are past the reach of the
     * core's first handler: the tool writes the core that reads an address,
     * and -pcrel reports the file (BINARIES.md 2.1, 5.5).
     */
    @Test
    void aFileThatSyncsAVoiceIsMeasuredFromTheHeadOfTheFirstHandler() throws IOException {
        Binaries.Binary binary = Binaries.binary(false, false, true, false, true);
        byte[] core = Binaries.carried(binary.name());
        Pieces table = Pieces.carried(binary);
        int heads = piece(table, "synced0_1").from();
        int general = piece(table, "effect0_2").from();
        assertTrue(heads < general, "the heads at " + heads + ", the general handler at "
                + general);
        // the end of the file's sources, counted from the core's first byte
        int handlers = Tune.getWord(core, Sndh.CORE_HANDLERS_AT);
        IntUnaryOperator end = rows -> Sndh.tunesEnd(core,
                Bound.of(List.of(syncedSource(rows))), new byte[0]) + handlers;
        int base = end.applyAsInt(1000);
        int step = end.applyAsInt(1100) - base;
        int rows = 1000 + (heads + Sndh.PCREL_REACH + (general - heads) / 2 - base) * 100 / step;
        int last = end.applyAsInt(rows);
        assertTrue(last > heads + Sndh.PCREL_REACH && last <= general + Sndh.PCREL_REACH,
                "a source of " + rows + " rows ends " + last + " bytes past the core's first"
                        + " byte, the heads at " + heads + " and the general handler at "
                        + general);
        List<byte[]> files = List.of(syncedSource(rows));
        byte[] sndh = Sndh.of(files, new Sndh.Options("Synced", null, null, false, false));
        assertEquals(Sndh.CORE_MAP, Tune.getWord(sndh,
                Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                "the core that reads an address");
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(files, new Sndh.Options("Synced", null, null, false, false,
                        Sndh.Ticks.PCREL)));
        assertEquals("the tunes end " + (last - heads) + " bytes past the core's first"
                + " handler, at " + heads + ", and a tick that reads a row through the"
                + " program counter reaches " + Sndh.PCREL_REACH, wrong.getMessage());
    }

    /** The piece of that name in a table. */
    private static Pieces.Piece piece(Pieces table, String name) {
        return table.pieces().stream().filter(one -> one.name().equals(name)).findFirst()
                .orElseThrow();
    }

    /** A tune that syncs voice A from a source's rows: a source of that
     *  many rows on syncToneA on Timer A from row 0, and copy from frame on
     *  setToneB on Timer B from row 1, which puts the tune on the core with
     *  the lookup in (BINARIES.md 2.1). */
    static byte[] syncedSource(int rows) {
        List<Two> values = new ArrayList<>();
        for (int i = 0; i < rows; i++) {
            values.add(new Two(100 + i % 64, i % 2));
        }
        Pair source = new Pair("long", Version12.repeating(values, 0));
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(0).put(Timer.A, Version12.starting(Version12.target(25), source,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(0, rows - 1)));
        effects.get(1).put(Timer.B, Version12.copying(Version12.target(15), Chip.prescaler(10), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        Map<Register, Integer> first = Map.of(Register.R7, 56, Register.R8, 15, Register.R9, 15);
        List<Row> table = new ArrayList<>();
        for (int r = 0; r < 4; r++) {
            table.add(new Row(r == 0 ? first : Map.of(), effects.get(r), Set.of(), Map.of()));
        }
        return ConformanceTest.schema(new Version12.Tune("Synced", "", "BinariesTest", 50,
                Version12.repeating(table, 0))).file();
    }

    /**
     * Version 10 encoding of the YMXS fade: a square on setR8 through
     * four volume tables.
     */
    static byte[] fade() {
        Version12.Tune tune = YmxsTest.fade();
        Schema.Made made = Schema.of(Padding.toUnit(Version12.read(tune), YmToYmxr.UNIT, new Report()));
        return Tune.write(made.columns(), made.sources(), made.rate(), YmToYmxr.UNIT,
                BuiltTunes.RING, new Report(), tune.title()).file();
    }

    @Test
    void aFileWhoseTunesEndPastTheReachIsRefusedWhereTheDisplacementWasAskedFor()
            throws IOException {
        // A tick of that core reads its row through a signed word
        // displacement from the instruction that reads it, so the tool
        // reads the file's last bound tune against the core's first byte
        // (BINARIES.md 5.5): the tool reports a file whose tunes end
        // further off, where init would report -1 on the machine. The tunes
        // of a set are a few hundred bytes each, so the core is padded to
        // the reach rather than the file filled with subtunes.
        List<byte[]> files = List.of(tune("turrican"));
        byte[] core = Arrays.copyOf(Binaries.core(false, false, true), Sndh.PCREL_REACH);
        Sndh.Options options = new Sndh.Options("Far", null, null, false, false,
                Sndh.Ticks.PCREL);
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(core, files, options));
        assertTrue(said(wrong).contains("past the core's first byte")
                && said(wrong).contains(String.valueOf(Sndh.PCREL_REACH)), said(wrong));
        // the same tunes on the core as it is, whose tunes end within
        // the reach
        assertTrue(Sndh.of(files, options).length > 0,
                "the core as assembled packs the tunes that end within its reach");
    }

    @Test
    void aFileWhoseTunesEndPastTheReachStandsOnTheCoreThatReadsAnAddress() throws IOException {
        // A source of 30,000 rows puts the file's one bound tune past the
        // reach by itself, so the core chosen for it reads a row through
        // an absolute address (Sndh.Ticks), and -pcrel reports such a file
        // rather than putting that core under it.
        List<byte[]> files = List.of(longSource(30000));
        byte[] sndh = Sndh.of(files, new Sndh.Options("Long", null, null, false, false));
        int flags = Tune.getWord(sndh, Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT);
        assertEquals(0, flags & Sndh.CORE_PCREL,
                "the core under a file past the reach reads an address");
        assertCombined(Binaries.core(false, false, false), sndh, files, tags(sndh));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(files, new Sndh.Options("Long", null, null, false, false,
                        Sndh.Ticks.PCREL)));
        assertTrue(said(wrong).contains("past the core's first byte")
                && said(wrong).contains(String.valueOf(Sndh.PCREL_REACH)), said(wrong));
    }

    /** A tune file of one source of that many rows, on `setR8`, so that
     *  its bound tune runs past {@link Sndh#PCREL_REACH} by itself. */
    private static byte[] longSource(int rows) {
        byte[][] c = new byte[Columns.C][8];
        c[7][0] = (byte) (0x80 | 0x3E);                  // voice A's tone alone
        c[0][0] = 0x40;
        c[1][0] = (byte) (0x80 | 1);
        int e0 = Columns.EFFECT;
        c[e0][0] = (byte) (0x80 | 8);                    // setR8
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 5);
        c[e0 + 3][0] = 100;
        byte[] source = new byte[rows];
        for (int i = 0; i < rows; i++) {
            source[i] = (byte) (i % 16);
        }
        source[rows - 1] = (byte) (0x80 | 12);           // the marker
        Sources sources = new Sources(List.of(Sources.Source.of(Effects.SID, 0, source, rows)));
        return Tune.write(new Columns(c, 0, 0b0001), sources, 50, YmToYmxr.UNIT,
                BuiltTunes.RING, new Report()).file();
    }

    /**
     * The same source through the first volume transformation of {@link
     * BuiltTunes#fade}, encoded as version 10.
     */
    static byte[] longMapped(int rows) {
        byte[][] c = new byte[Columns.MAPPED][8];
        c[7][0] = (byte) (0x80 | 0x3E);                  // voice A's tone alone
        c[0][0] = 0x40;
        c[1][0] = (byte) (0x80 | 1);
        int e0 = Columns.EFFECT;
        c[e0][0] = (byte) (0x80 | 8);                    // setR8
        c[e0 + 1][0] = (byte) (0x80 | 1);
        c[e0 + 2][0] = (byte) (0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET | 5);
        c[e0 + 3][0] = 100;
        c[Columns.MAPPING][0] = (byte) (0x80 | 1);       // through transformation 1
        byte[] source = new byte[rows];
        for (int i = 0; i < rows; i++) {
            source[i] = (byte) (i % 16);
        }
        source[rows - 1] = (byte) (0x80 | 12);           // the marker
        Sources sources = new Sources(List.of(Sources.Source.of(Effects.SID, 0, source, rows)));
        return Tune.write(new Columns(c, 0, Columns.MAPS | 0b0001, BuiltTunes.fade()), sources,
                50, YmToYmxr.UNIT, BuiltTunes.RING, new Report()).file();
    }

    @Test
    void aCoreWithoutTheRowReadThroughTheProgramCounterIsRejectedWhereItWasAskedFor()
            throws IOException {
        List<byte[]> files = List.of(tune("chambers"));
        Sndh.Options options = new Sndh.Options("Pcrel", null, null, false, false,
                Sndh.Ticks.PCREL);
        byte[] address = Binaries.core(false, false, false);
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(address, files, options));
        assertTrue(said(wrong).contains("flags at " + Sndh.CORE_FLAGS_AT)
                && said(wrong).contains("needs bit 2 set"), said(wrong));
    }

    @Test
    void aCoreWithoutTheLeanTickIsRejectedWhereTheLeanTickWasAskedFor() throws IOException {
        List<byte[]> files = List.of(tune("chambers"));
        Sndh.Options lean = new Sndh.Options("Lean", null, null, false, true);
        Sndh.Options both = new Sndh.Options("Both", null, null, true, true);
        for (Sndh.Options options : List.of(lean, both)) {
            byte[] without = Binaries.core(options.monitor(), false, false);
            IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                    () -> Sndh.of(without, files, options));
            assertTrue(said(wrong).contains("flags at " + Sndh.CORE_FLAGS_AT)
                    && said(wrong).contains("needs bit 1 set"), said(wrong));
            Sndh.checkCore(Binaries.core(options.monitor(), true, false), options.monitor(),
                    true, Sndh.binds(files));
        }
    }

    @Test
    void aCoreWithoutTheMonitorIsRejectedWhereTheMonitorWasAskedFor() throws IOException {
        List<byte[]> files = List.of(tune("chambers"));
        Sndh.Options options = new Sndh.Options("Watched", null, null, true, false);
        byte[] core = Binaries.core();
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Sndh.of(core, files, options));
        assertTrue(said(wrong).contains("flags at " + Sndh.CORE_FLAGS_AT)
                && said(wrong).contains("needs bit 0 set"), said(wrong));
        byte[] sndh = Sndh.of(Binaries.core(true, false, true), files, options);
        assertEquals(Sndh.CORE_MONITOR | Sndh.CORE_PCREL, Tune.getWord(sndh,
                Sndh.even(tags(sndh).end()) + Sndh.CORE_FLAGS_AT),
                "the monitor core passes the same check");
    }

    @Test
    void aSetClaimingTimersCAndDAtAnotherRateMakesNoProgram() throws IOException {
        byte[] sndh = Sndh.of(List.of(tune("four-timers")),
                new Sndh.Options("Four", null, null, false, false));
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Prg.of(sndh, 0));
        assertEquals("the set claims Timers C and D at 60 Hz: the program's VBL is a 50 Hz"
                + " clock, so this set needs a separate host", wrong.getMessage());
        IllegalArgumentException vbl = assertThrows(IllegalArgumentException.class,
                () -> Prg.of(sndh, 0, Sndh.Asked.VBL));
        assertEquals("-vbl requires every subtune to play at 50 Hz", vbl.getMessage());
        IllegalArgumentException timer = assertThrows(IllegalArgumentException.class,
                () -> Prg.of(sndh, 0, Sndh.Asked.TIMER_C));
        assertEquals("the set claims Timer C and the clock asked for is Timer C: the"
                + " player's handler has that timer", timer.getMessage());
    }

    @Test
    void aSetClaimingTimersCAndDAtFiftyHertzPlaysFromTheVblAlone() throws IOException {
        assertEquals("abcdy", tags(four(50)).flag());
        for (String letters : List.of("abcdy", "cdy")) {
            byte[] sndh = flagged(four(50), letters);
            byte[] prg = Prg.of(sndh, 0);
            assertEquals(Prg.FLAG_VBL, Tune.getWord(prg, 28 + Prg.STUB_FLAGS_AT));
            assertEquals(50, Tune.getWord(prg, 28 + Prg.STUB_RATE_AT));
            assertEquals("  it plays from          the VBL on a 50 Hz colour display alone, the"
                    + " set claims Timers C and D", plays(sndh, prg, Sndh.Asked.CHOSEN));
            assertArrayEquals(prg, Prg.of(sndh, 0, Sndh.Asked.CHOSEN, true),
                    "-pal changes no byte");
        }
    }

    /** The frame timer of a set that claims Timer C is Timer D: at 50 Hz
     *  beside the VBL of a colour display, and at another rate alone. */
    @Test
    void theFrameTimerIsOneTheSetLeavesFree() throws IOException {
        Map<String, Character> timers = Map.of("y", 'C', "aby", 'C', "abdy", 'C', "cy", 'D',
                "abcy", 'D');
        for (Map.Entry<String, Character> one : timers.entrySet()) {
            boolean claimed = one.getKey().contains("c");
            int bits = claimed ? Prg.FLAG_TIMER_D : 0;
            for (int rate : new int[] {50, 60}) {
                byte[] sndh = flagged(four(rate), one.getKey());
                byte[] prg = Prg.of(sndh, 0);
                boolean display = claimed && rate == 50;
                assertEquals(bits | (display ? Prg.FLAG_PAL : 0),
                        Tune.getWord(prg, 28 + Prg.STUB_FLAGS_AT), one + " at " + rate);
                assertEquals("  it plays from          "
                        + (display ? "the VBL on a 50 Hz colour display, otherwise " : "")
                        + "Timer " + one.getValue() + (rate == 50
                        ? ", 150 ticks a second and a row every 3"
                        : ", 240 ticks a second and a row every 4"),
                        plays(sndh, prg, Sndh.Asked.CHOSEN));
            }
        }
    }

    /** The kit's tune of four timers at a rate, in an SNDH file. */
    private static byte[] four(int rate) throws IOException {
        return four(rate, false);
    }

    /** The same, {@code monitor} on the core with the raster monitor. */
    private static byte[] four(int rate, boolean monitor) throws IOException {
        byte[] file = tune("four-timers").clone();
        Tune.putWord(file, Tune.FRAME_RATE_AT, rate);
        return Sndh.of(List.of(file), new Sndh.Options("Four", null, null, monitor, false));
    }

    /** An SNDH file of {@link #four} with the FLAG letters named, its clock
     *  tag !V where they claim Timer C and TC otherwise, as the writer sets
     *  it. */
    private static byte[] flagged(byte[] sndh, String letters) {
        int at = Prg.find(sndh, "~abcdy", 0, sndh.length) + 1;
        for (int i = 0; i < 6; i++) {
            sndh[at + i] = (byte) (i < letters.length() ? letters.charAt(i) : 0);
        }
        if (!letters.contains("c")) {
            int clock = Prg.find(sndh, "!V", 0, sndh.length);
            sndh[clock] = 'T';
            sndh[clock + 1] = 'C';
        }
        return sndh;
    }

    @Test
    void aSetWithoutTimerCLeavesBitOneClear() throws IOException {
        byte[] file = tune("chambers").clone();
        Tune.putWord(file, Tune.FRAME_RATE_AT, 60);
        byte[] prg = Prg.of(Sndh.of(List.of(file), new Sndh.Options("Sixty", null, null, false, false)),
                0);
        assertEquals(0, Tune.getWord(prg, 28 + Prg.STUB_FLAGS_AT), "neither flag");
        assertEquals(60, Tune.getWord(prg, 28 + Prg.STUB_RATE_AT));
    }

    @Test
    void aTitleThatReadsLikeATagPatchesNothing() throws IOException {
        byte[] sndh = Sndh.of(List.of(tune("chambers")),
                new Sndh.Options("TC##HDNS FLAG~c", "##99", null, false, false));
        Tags tags = tags(sndh);
        assertEquals("TC##HDNS FLAG~c", tags.text().get("TITL"));
        assertEquals("##99", tags.text().get("COMM"));
        byte[] prg = Prg.of(sndh, 0);
        assertEquals(1, Tune.getWord(prg, 28 + Prg.STUB_SUBTUNES_AT));
        assertEquals(50, Tune.getWord(prg, 28 + Prg.STUB_RATE_AT));
        assertEquals(0, Tune.getWord(prg, 28 + Prg.STUB_FLAGS_AT), "the FLAG tag reads ~y");
        assertEquals(Sndh.even(tags.end()), Tune.getLong(prg, 28 + Prg.STUB_CORE_AT),
                "the core's offset");
    }

    @Test
    void aFileThatIsNotAnSndhFileMakesNoProgram() throws IOException {
        byte[] core = Binaries.core();
        for (byte[] file : List.of(core, new byte[0])) {
            IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                    () -> Prg.of(file, 0));
            assertTrue(said(wrong).contains("no SNDH at 12"), said(wrong));
        }
        byte[] sndh = Sndh.of(List.of(tune("circus")), new Sndh.Options("Cut", null, null, false, false));
        byte[] cut = Arrays.copyOf(sndh, tags(sndh).end() - 4);
        IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                () -> Prg.of(cut, 0));
        assertTrue(said(wrong).contains("no HDNS"), said(wrong));
    }

    /** The row {@code it plays from} of the program's report (tools.md
     *  13.3), as {@code ymxr-prg} prints it. */
    private static String plays(byte[] sndh, byte[] prg, Sndh.Asked asked) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Prg.made(new Report(true, new PrintStream(buffer, true, StandardCharsets.UTF_8)),
                sndh, prg, 0, asked);
        return buffer.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.startsWith("  it plays from")).findFirst().orElse("");
    }

    /**
     * {@code -pal} on a file that leaves the stub Timer C (BINARIES.md
     * 4.3): bit 2 of the flags word set, every other byte of the program
     * as without it, and the report's row of the two clocks the display
     * selects between.
     */
    @Test
    void theClockLeftToTheDisplaySetsBitTwo() throws IOException {
        byte[] sndh = Sndh.of(List.of(tune("chambers")),
                new Sndh.Options("Fifty", null, null, false, false));
        byte[] plain = Prg.of(sndh, 0);
        byte[] pal = Prg.of(sndh, 0, Sndh.Asked.CHOSEN, true);
        assertEquals(0, Tune.getWord(plain, Prg.HEADER + Prg.STUB_FLAGS_AT));
        assertEquals(Prg.FLAG_PAL, Tune.getWord(pal, Prg.HEADER + Prg.STUB_FLAGS_AT));
        assertEquals("  it plays from          the VBL on a 50 Hz colour display, otherwise"
                + " Timer C, 150 ticks a second and a row every 3",
                plays(sndh, pal, Sndh.Asked.CHOSEN));
        assertEquals("  it plays from          Timer C, 150 ticks a second and a row every 3",
                plays(sndh, plain, Sndh.Asked.CHOSEN));
        Tune.putWord(pal, Prg.HEADER + Prg.STUB_FLAGS_AT, 0);
        assertArrayEquals(plain, pal, "the flags word alone differs");
    }

    /** {@code -pal} on a file whose clock tag is !V and whose set leaves
     *  Timer C free: the caller's clock is over the tag's, so bit 2 is set
     *  and bit 1 clear. */
    @Test
    void theClockLeftToTheDisplayIsOverTheClockTag() throws IOException {
        byte[] tagged = Sndh.of(List.of(tune("chambers")), new Sndh.Options("Tagged", null,
                null, false, false, Sndh.Ticks.CHOSEN, Sndh.Asked.VBL));
        assertEquals("!V", tags(tagged).clock());
        byte[] vbl = Prg.of(tagged, 0);
        assertEquals(Prg.FLAG_VBL, Tune.getWord(vbl, Prg.HEADER + Prg.STUB_FLAGS_AT));
        assertEquals("  it plays from          the VBL on a 50 Hz colour display alone, the"
                + " file's clock tag", plays(tagged, vbl, Sndh.Asked.CHOSEN));
        byte[] pal = Prg.of(tagged, 0, Sndh.Asked.CHOSEN, true);
        assertEquals(Prg.FLAG_PAL, Tune.getWord(pal, Prg.HEADER + Prg.STUB_FLAGS_AT));
    }

    /** A core with the raster monitor waits for the beam, so its program
     *  plays from the VBL alone with Timer C claimed too, and from a timer
     *  where the caller selects one; and it is an error at another rate
     *  than 50 Hz. */
    @Test
    void theRasterMonitorPlaysFromTheVblAlone() throws IOException {
        byte[] watched = flagged(four(50, true), "cy");
        byte[] prg = Prg.of(watched, 0);
        assertEquals(Prg.FLAG_VBL, Tune.getWord(prg, Prg.HEADER + Prg.STUB_FLAGS_AT));
        assertEquals("  it plays from          the VBL on a 50 Hz colour display alone, the"
                + " file's clock tag", plays(watched, prg, Sndh.Asked.CHOSEN));
        assertEquals(Prg.FLAG_PAL | Prg.FLAG_TIMER_D, Tune.getWord(
                Prg.of(watched, 0, Sndh.Asked.CHOSEN, true), Prg.HEADER + Prg.STUB_FLAGS_AT));
        byte[] sixty = flagged(four(60, true), "cy");
        String line = "the raster monitor needs the VBL, a 50 Hz clock, and the set plays at ";
        assertEquals(line + "60 Hz", assertThrows(IllegalArgumentException.class,
                () -> Prg.of(sixty, 0)).getMessage());
        assertTrue(Files.readString(Path.of("doc/BINARIES.md")).contains(line + "H Hz"),
                "BINARIES.md 4.5 has the line");
    }

    /** {@code -pal} on a set with a subtune at another rate than 50 Hz, a
     *  single tune or a set of one rate or of two: the stub's VBL is a
     *  50 Hz clock. */
    @Test
    void theClockLeftToTheDisplayRequiresFiftyHertz() throws IOException {
        byte[] fifty = tune("chambers");
        byte[] sixty = fifty.clone();
        Tune.putWord(sixty, Tune.FRAME_RATE_AT, 60);
        for (List<byte[]> set : List.of(List.of(sixty), List.of(sixty, sixty),
                List.of(fifty, sixty))) {
            byte[] sndh = Sndh.of(set, new Sndh.Options("Sixty", null, null, false, false));
            IllegalArgumentException wrong = assertThrows(IllegalArgumentException.class,
                    () -> Prg.of(sndh, 0, Sndh.Asked.CHOSEN, true));
            assertEquals("-pal requires every subtune to play at 50 Hz", said(wrong));
            Prg.of(sndh, 0);
        }
    }
}
