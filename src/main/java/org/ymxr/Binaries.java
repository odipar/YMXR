package org.ymxr;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The assembled 68000 programs: the cores for SNDH files and the stub of a
 * program (doc/BINARIES.md).
 *
 * <p>There are ninety-six cores, which differ in seven switches: the raster
 * monitor, lean ticks, sources that are read through absolute addresses,
 * deferred starts, lookups for mappings and cuts, callbacks, and the ring of
 * slots for a buffered player. The ring and lean ticks do not go together.
 * Every core supports the claim list of a tune (SPEC.md 3.6). A tool only
 * selects the lookups and the deferred starts if a subtune needs them. By
 * default a source is read through the program counter.
 *
 * <p>The build assembles the files in {@code 68k}, and copies them into the
 * classes. A tool therefore does not need an assembler.
 */
final class Binaries {

    /** Where the files are in the classes. */
    static final String CARRIED = "/org/ymxr/68k/";

    /** A file: its name, the source that it is assembled from, and the
     *  switches for rmac. */
    record Binary(String name, String source, List<String> defines) {
    }

    static final Binary CORE = binary(false, false, true, false, false);

    static final Binary STUB = new Binary("YMXR_prg.bin", "YMXR_prg.S", List.of());
    static final Binary CLOCK = new Binary("YMXR_clock.bin", "YMXR_clock.S", List.of());
    static final Binary HOST = new Binary("YMXR_host.bin", "YMXR_host.S", List.of());
    static final Binary FRONT = new Binary("YMXR_set.bin", "YMXR_set.S", List.of());

    /** The front of a host player that can use a resident bank. */
    static final Binary HOST_BANK = new Binary("YMXR_host-bank.bin", "YMXR_host.S",
            List.of("-dYMXR_BANK=1"));

    /** The plain core with pitch tables (SPEC.md 9, a proposal), and the same
     *  with lean ticks. They are assembled besides the ninety-six cores. */
    static final Binary PITCH = new Binary("YMXR_sndh-pitch.bin", "YMXR_sndh.S",
            List.of("-dYMXR_PITCH=1"));
    static final Binary PITCH_LEAN = new Binary("YMXR_sndh-pitch-lean.bin", "YMXR_sndh.S",
            List.of("-dYMXR_PITCH=1", "-dYMXR_NEST=0", "-dYMXR_AEOI=1"));

    private Binaries() {
    }

    /**
     * All files in the order of the build: the thirty-two cores without
     * callbacks, the same thirty-two with callbacks, the thirty-two buffered
     * cores in the same order, the stub, the clock for mixed rates, the front
     * of a host player, the front of a set, the front of a host player that
     * can use a resident bank, and the two cores with pitch tables.
     */
    static List<Binary> all() {
        List<Binary> all = new ArrayList<>();
        for (boolean callbacks : new boolean[] {false, true}) {
        for (boolean map : new boolean[] {false, true}) {
            for (boolean defer : new boolean[] {false, true}) {
                for (boolean pcrel : new boolean[] {true, false}) {
                    for (boolean lean : new boolean[] {false, true}) {
                        for (boolean monitor : new boolean[] {false, true}) {
                            all.add(binary(monitor, lean, pcrel, defer, map, callbacks));
                        }
                    }
                }
            }
        }
        }
        for (boolean callbacks : new boolean[] {false, true}) {
        for (boolean map : new boolean[] {false, true}) {
            for (boolean defer : new boolean[] {false, true}) {
                for (boolean pcrel : new boolean[] {true, false}) {
                    for (boolean monitor : new boolean[] {false, true}) {
                        all.add(binary(monitor, false, pcrel, defer, map, callbacks, true));
                    }
                }
            }
        }
        }
        all.add(STUB);
        all.add(CLOCK);
        all.add(HOST);
        all.add(FRONT);
        all.add(HOST_BANK);
        all.add(PITCH);
        all.add(PITCH_LEAN);
        return all;
    }

    /** The core without switches. */
    static byte[] core() {
        return carried(CORE.name());
    }

    /** The core with these three switches, without deferred starts. */
    static byte[] core(boolean monitor, boolean lean, boolean pcrel) {
        return core(monitor, lean, pcrel, false);
    }

    /**
     * The core with these four switches, without lookups.
     */
    static byte[] core(boolean monitor, boolean lean, boolean pcrel, boolean defer) {
        return core(monitor, lean, pcrel, defer, false);
    }

    /** The core with these five switches, without callbacks. */
    static byte[] core(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                       boolean map) {
        return core(monitor, lean, pcrel, defer, map, false);
    }

    /** The core with these six switches, without the ring. */
    static byte[] core(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                       boolean map, boolean callbacks) {
        return carried(binary(monitor, lean, pcrel, defer, map, callbacks).name());
    }

    /** The core with these seven switches. */
    static byte[] core(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                       boolean map, boolean callbacks, boolean buffered) {
        return carried(binary(monitor, lean, pcrel, defer, map, callbacks, buffered).name());
    }

    /** The file for these three switches, without deferred starts. */
    static Binary binary(boolean monitor, boolean lean, boolean pcrel) {
        return binary(monitor, lean, pcrel, false);
    }

    /**
     * The file for these four switches, without lookups.
     */
    static Binary binary(boolean monitor, boolean lean, boolean pcrel, boolean defer) {
        return binary(monitor, lean, pcrel, defer, false);
    }

    /**
     * The file for these five switches, without callbacks.
     */
    static Binary binary(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                         boolean map) {
        return binary(monitor, lean, pcrel, defer, map, false);
    }

    /** The file for these six switches, without the ring. */
    static Binary binary(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                         boolean map, boolean callbacks) {
        return binary(monitor, lean, pcrel, defer, map, callbacks, false);
    }

    /**
     * The core with these switches. They add their names to the file name in
     * this order:
     *
     * <ul>
     * <li>-perf: the raster monitor, with which ticks mark the background
     * <li>-lean: ticks that do not lower the interrupt level and do not write
     *     an end of interrupt
     * <li>-abs: sources that are read through absolute addresses, instead of
     *     through the program counter
     * <li>-defer: deferred starts, which a subtune with bit 4 of the effects
     *     byte needs
     * <li>-map: lookups, which a subtune with bit 5 or 6 of the effects byte
     *     needs
     * <li>-cb: callbacks
     * <li>-buf: the ring of slots, for a buffered player (BINARIES.md 2.12);
     *     it does not go together with -lean
     * </ul>
     *
     * <p>A core with -map reads bound tunes of versions 7 to 11, and the
     * others 7 to 9 (doc/BINARIES.md 2).
     */
    static Binary binary(boolean monitor, boolean lean, boolean pcrel, boolean defer,
                         boolean map, boolean callbacks, boolean buffered) {
        if (buffered && lean) {
            throw new IllegalArgumentException("a buffered core has none of the lean ticks");
        }
        StringBuilder name = new StringBuilder("YMXR_sndh");
        List<String> defines = new ArrayList<>();
        if (monitor) {
            name.append("-perf");
            defines.add("-dYMXR_PERF=1");
        }
        if (lean) {
            name.append("-lean");
            defines.add("-dYMXR_NEST=0");
            defines.add("-dYMXR_AEOI=1");
        }
        if (!pcrel) {
            name.append("-abs");
            defines.add("-dYMXR_PCREL=0");
        }
        if (defer) {
            name.append("-defer");
            defines.add("-dYMXR_DEFER=1");
        }
        if (map) {
            name.append("-map");
            defines.add("-dYMXR_MAP=1");
        }
        if (callbacks) {
            name.append("-cb");
            defines.add("-dYMXR_CALLBACKS=1");
        }
        if (buffered) {
            name.append("-buf");
            defines.add("-dYMXR_BUFFERED=1");
        }
        return new Binary(name + ".bin", "YMXR_sndh.S", List.copyOf(defines));
    }

    /** The stub of a program. */
    static byte[] stub() {
        return carried(STUB.name());
    }

    /**
     * The bytes of a file in the classes.
     *
     * @throws IllegalStateException if the classes do not have it
     */
    static byte[] carried(String name) {
        try (InputStream in = Binaries.class.getResourceAsStream(CARRIED + name)) {
            if (in == null) {
                throw new IllegalStateException("no binary carried at " + CARRIED + name
                        + ": the build's binaries step writes it");
            }
            return in.readAllBytes();
        } catch (IOException failed) {
            throw new UncheckedIOException(failed);
        }
    }

    /**
     * Assembles a source with rmac, as raw code for the 68000. The include
     * path is {@code sources}, where the core finds the player, and the
     * switches of the binary come after it.
     *
     * @throws IllegalStateException if rmac does not run or fails
     */
    static byte[] assemble(Path rmac, Path sources, Binary binary) throws IOException {
        Path work = Files.createTempDirectory("ymxr68k");
        try {
            Path out = work.resolve(binary.name());
            List<String> command = new ArrayList<>(
                    List.of(rmac.toString(), "-m68000", "-fr", "-i" + sources));
            command.addAll(binary.defines());
            command.add("-o");
            command.add(out.toString());
            command.add(sources.resolve(binary.source()).toString());
            Process run = new ProcessBuilder(command).redirectErrorStream(true).start();
            byte[] said = run.getInputStream().readAllBytes();
            if (run.waitFor() != 0 || !Files.exists(out)) {
                throw new IllegalStateException(rmac + " gave "
                        + new String(said, StandardCharsets.UTF_8).trim());
            }
            return Files.readAllBytes(out);
        } catch (IOException failed) {
            throw new IllegalStateException(rmac + " did not run: " + failed.getMessage(),
                    failed);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(stopped);
        } finally {
            try (Stream<Path> tree = Files.walk(work)) {
                for (Path path : tree.sorted(Comparator.reverseOrder()).toList()) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    /**
     * {@code Binaries DIR... [-aRMAC] [-sSOURCES]}: assembles all files,
     * writes them into each directory, and prints a line with the size of
     * each. For each core it also writes the table of its pieces, which the
     * linker needs (doc/LINKER.md). {@code -a} sets the assembler, which is
     * {@code rmac} by default, and {@code -s} the directory of the sources,
     * which is {@code 68k} by default. If a file cannot be assembled, the
     * build stops with the message.
     */
    public static void main(String[] args) throws IOException {
        List<Path> into = new ArrayList<>();
        Path rmac = Path.of("rmac");
        Path sources = Path.of("68k");
        for (String arg : args) {
            if (arg.startsWith("-a")) {
                rmac = Path.of(arg.substring(2));
            } else if (arg.startsWith("-s")) {
                sources = Path.of(arg.substring(2));
            } else if (arg.startsWith("-")) {
                usage();
                return;
            } else {
                into.add(Path.of(arg));
            }
        }
        if (into.isEmpty()) {
            usage();
            return;
        }
        for (Path at : into) {
            Files.createDirectories(at);
        }
        // Each run of rmac uses a separate temporary directory, so that the
        // files can be assembled on all processors at the same time. They are
        // written and reported in the order of all().
        Path assembler = rmac;
        Path from = sources;
        List<Binary> binaries = all();
        ExecutorService pool = Executors.newFixedThreadPool(
                Runtime.getRuntime().availableProcessors());
        List<Future<Built>> built = new ArrayList<>();
        for (Binary binary : binaries) {
            built.add(pool.submit(() -> Built.of(assembler, from, binary)));
        }
        pool.shutdown();
        for (int i = 0; i < binaries.size(); i++) {
            Binary binary = binaries.get(i);
            Built one;
            try {
                one = built.get(i).get();
            } catch (ExecutionException failed) {
                throw new IllegalStateException(failed.getCause());
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(stopped);
            }
            if (one.failed() != null) {
                System.err.println(one.failed());
                System.exit(1);
                return;
            }
            for (Path at : into) {
                Files.write(at.resolve(binary.name()), one.code());
            }
            System.out.printf("%-38s %5d bytes%n", binary.name(), one.code().length);
            Pieces table = one.table();
            if (table != null) {
                for (Path at : into) {
                    Files.writeString(at.resolve(Pieces.name(binary)), table.text(),
                            StandardCharsets.US_ASCII);
                }
                System.out.printf("%-38s %5d pieces, %d fields%n", Pieces.name(binary),
                        table.pieces().size(), table.fields().size());
            }
        }
    }

    /** The result for a file: its code, the table of its pieces if there is
     *  one, or the message of the step that failed. */
    private record Built(byte[] code, @Nullable Pieces table, @Nullable String failed) {

        static Built of(Path rmac, Path sources, Binary binary) throws IOException {
            byte[] code;
            try {
                code = assemble(rmac, sources, binary);
            } catch (IllegalStateException failed) {
                return new Built(new byte[0], null, "binaries: no " + binary.name()
                        + " assembled from " + sources.resolve(binary.source())
                        + " with an assembler at " + rmac + ": " + failed.getMessage()
                        + ". The build needs rmac, and -Drmac=PATH names another.");
            }
            if (!Pieces.cuts(binary)) {
                return new Built(code, null, null);
            }
            try {
                return new Built(code, Pieces.cut(rmac, sources, binary), null);
            } catch (IllegalStateException failed) {
                return new Built(code, null, "binaries: no table cut from " + binary.name()
                        + ": " + failed.getMessage());
            }
        }
    }

    private static void usage() {
        System.err.println("Binaries DIR... [-aRMAC] [-sSOURCES]");
        System.exit(2);
    }
}
