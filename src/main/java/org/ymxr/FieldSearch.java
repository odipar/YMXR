package org.ymxr;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/**
 * Finds the fields of a core (doc/LINKER.md, The library). Each assembly adds
 * {@value #PAD} bytes after a set of the pieces. A field is the distance
 * between two labels, so it changes by {@value #PAD} for each padded piece
 * between them. The changes of a field in all assemblies together fit one run
 * of pieces, and these are the pieces that the field refers across.
 *
 * <p>With one assembly for each piece the same fields are found, but the
 * ninety-six cores have up to 374 pieces each.
 */
final class FieldSearch {

    /** The bytes after a padded piece. The core with the lookup has gaps that
     *  depend on offsets modulo 256, and with a multiple of 256 they keep
     *  their lengths. Only the high byte of a word changes. */
    static final int PAD = 256;

    /** The bytes after every piece in the check of a core without gaps. This
     *  changes the low byte of a field. */
    static final int SMALL_PAD = 2;

    /** The number of sets, and the number of sets that each piece is in. With
     *  more sets fewer changes fit two runs, and with more pieces in a set
     *  more sets are out of the range of a word. */
    static final int SETS = 16;
    private static final int OF_A_PIECE = 2;

    /** The most pieces that an assembly pads. The high byte of a word cannot
     *  count more. */
    static final int MOST = 127;

    /** Assembles the core with {@code pad} bytes after each of the pieces
     *  that have one of these names, and returns it without those bytes. */
    interface Padded {
        byte[] core(Set<String> names, int pad) throws IOException;
    }

    /** The name of the core, for the messages. */
    private final String name;
    private final byte[] core;
    /** For each piece, in the order of the core, the name under which it is
     *  padded: that of the first of two twins, or else of the piece. */
    private final List<String> names;
    private final Padded padded;

    /** The names that each assembly pads, and the core that it writes. */
    private final List<Set<String>> sets = new ArrayList<>();
    private final List<byte[]> cores = new ArrayList<>();

    /** For i from 0 to the number of pieces, the number of padded pieces
     *  before piece i in each assembly. */
    private int[][] before = new int[0][];
    /** The i for each row of {@link #before}, by its {@link #key}. */
    private final Map<Long, Integer> rows = new HashMap<>();

    FieldSearch(String name, byte[] core, List<String> names, Padded padded) {
        this.name = name;
        this.core = core;
        this.names = List.copyOf(names);
        this.padded = padded;
    }

    /**
     * The fields, in the order of the core.
     *
     * @param gaps whether the core has gaps that depend on offsets modulo 256
     * @throws IllegalStateException if rmac fails with one padded piece, or
     *     if a change of the core fits no run of pieces
     */
    List<Pieces.Field> fields(boolean gaps) throws IOException {
        List<Set<String>> next = drawn();
        Map<List<Integer>, Map<String, Integer>> known = new HashMap<>();
        Map<Integer, List<Integer>> changes = Map.of();
        while (!next.isEmpty()) {
            for (Set<String> set : next) {
                assemble(set);
            }
            count();
            changes = changes();
            known.clear();
            next = new ArrayList<>();
            Set<String> apart = new LinkedHashSet<>();
            for (Map.Entry<Integer, List<Integer>> change : changes.entrySet()) {
                if (known.containsKey(change.getValue())) {
                    continue;
                }
                List<Map<String, Integer>> fitting = fitting(change.getValue());
                if (fitting.isEmpty()) {
                    throw new IllegalStateException(name + ": the word at " + change.getKey()
                            + " changes, and is not the distance between two labels");
                }
                known.put(change.getValue(), fitting.get(0));
                if (fitting.size() > 1) {
                    separate(fitting.get(0), fitting.get(1), apart);
                }
            }
            if (!apart.isEmpty()) {
                next.add(apart);
            }
        }
        List<Pieces.Field> fields = new ArrayList<>();
        for (Map.Entry<Integer, List<Integer>> change : changes.entrySet()) {
            fields.add(new Pieces.Field(change.getKey(), 2,
                    new LinkedHashMap<>(known.get(change.getValue()))));
        }
        if (!gaps) {
            check(fields);
        }
        return fields;
    }

    /** The first sets. The seed is fixed, so that every build assembles the
     *  same ones. */
    private List<Set<String>> drawn() {
        List<Set<String>> drawn = new ArrayList<>();
        for (int i = 0; i < SETS; i++) {
            drawn.add(new LinkedHashSet<>());
        }
        Random random = new Random(1);
        for (String one : new LinkedHashSet<>(names)) {
            for (int i = 0; i < OF_A_PIECE; ) {
                if (drawn.get(random.nextInt(SETS)).add(one)) {
                    i++;
                }
            }
        }
        drawn.removeIf(Set::isEmpty);
        return drawn;
    }

    /** Assembles the core with a set of padded pieces. With too many bytes a
     *  displacement is out of the range of a word, and rmac fails. The set is
     *  then assembled in two halves. */
    private void assemble(Set<String> set) throws IOException {
        if (set.size() == 1 || names.stream().filter(set::contains).count() <= MOST) {
            try {
                byte[] code = padded.core(set, PAD);
                sets.add(set);
                cores.add(code);
                return;
            } catch (IllegalStateException failed) {
                if (set.size() == 1) {
                    throw failed;
                }
            }
        }
        List<String> all = new ArrayList<>(set);
        assemble(new LinkedHashSet<>(all.subList(0, all.size() / 2)));
        assemble(new LinkedHashSet<>(all.subList(all.size() / 2, all.size())));
    }

    /** Counts the padded pieces before each piece. */
    private void count() {
        before = new int[names.size() + 1][sets.size()];
        rows.clear();
        for (int i = 0; i < before.length; i++) {
            for (int n = 0; i > 0 && n < sets.size(); n++) {
                before[i][n] = before[i - 1][n] + (sets.get(n).contains(names.get(i - 1)) ? 1 : 0);
            }
            rows.put(key(before[i]), i);
        }
    }

    /** For each word that changes, the change in each assembly, as a number
     *  of padded pieces. */
    private Map<Integer, List<Integer>> changes() {
        Map<Integer, List<Integer>> changes = new TreeMap<>();
        for (int at = 0; at < core.length; at++) {
            for (byte[] code : cores) {
                if (code[at] == core[at]) {
                    continue;
                }
                if ((at & 1) != 0) {
                    throw new IllegalStateException(name + ": the byte at " + at
                            + " changes with a pad of " + PAD + ", and a field is a word");
                }
                List<Integer> change = new ArrayList<>();
                for (byte[] one : cores) {
                    // modulo 2^16, because in a core above 32 KB the padding
                    // can bring a field outside the range of a signed word
                    change.add((int) (byte) (one[at] - core[at]));
                }
                changes.put(at, change);
                break;
            }
        }
        return changes;
    }

    /** The coefficients of the pieces for each run that has this change: 1 if
     *  the field grows with the piece, and -1 if it becomes smaller. For two
     *  twins it is the sum. */
    private List<Map<String, Integer>> fitting(List<Integer> change) {
        int[] by = change.stream().mapToInt(Integer::intValue).toArray();
        List<Map<String, Integer>> fitting = new ArrayList<>();
        for (int from = 0; from < before.length; from++) {
            Integer to = rows.get(key(before[from]) + key(by));
            if (to == null) {
                continue;
            }
            int[] sum = before[from].clone();
            Arrays.setAll(sum, n -> sum[n] + by[n]);
            if (!Arrays.equals(sum, before[to])) {
                continue;
            }
            Map<String, Integer> moves = new TreeMap<>();
            for (int i = Math.min(from, to); i < Math.max(from, to); i++) {
                moves.merge(names.get(i), to > from ? 1 : -1, Integer::sum);
            }
            if (!fitting.contains(moves)) {
                fitting.add(moves);
            }
        }
        return fitting;
    }

    /** A number for a row of counts. That of the sum of two rows is the sum
     *  of their numbers. */
    private static long key(int[] counts) {
        long key = 0;
        long factor = 1;
        for (int count : counts) {
            factor *= 0x9E3779B97F4A7C15L;
            key += count * factor;
        }
        return key;
    }

    /** Adds a piece to the set {@code apart} if the set does not yet have
     *  different changes for these two runs. */
    private static void separate(Map<String, Integer> one, Map<String, Integer> other,
                                 Set<String> apart) {
        int difference = 0;
        for (String name : apart) {
            difference += one.getOrDefault(name, 0) - other.getOrDefault(name, 0);
        }
        if (difference != 0) {
            return;
        }
        Set<String> all = new LinkedHashSet<>(one.keySet());
        all.addAll(other.keySet());
        for (String name : all) {
            if (!apart.contains(name)
                    && !one.getOrDefault(name, 0).equals(other.getOrDefault(name, 0))) {
                apart.add(name);
                return;
            }
        }
    }

    /** Assembles the core with a small pad after every piece, and compares
     *  every byte with the one that the fields lead to. This finds a field of
     *  a single byte, which does not change with a pad of 256. */
    private void check(List<Pieces.Field> fields) throws IOException {
        byte[] code = padded.core(new LinkedHashSet<>(names), SMALL_PAD);
        byte[] expected = core.clone();
        for (Pieces.Field field : fields) {
            int value = Pieces.value(core, field.at(), 2);
            for (int c : field.moves().values()) {
                value += c * SMALL_PAD;
            }
            expected[field.at()] = (byte) (value >> 8);
            expected[field.at() + 1] = (byte) value;
        }
        int at = Arrays.mismatch(expected, code);
        if (at >= 0) {
            throw new IllegalStateException(name + ": the byte at " + at + " is " + (code[at] & 0xFF)
                    + " with a pad of " + SMALL_PAD + " after every piece, and "
                    + (expected[at] & 0xFF) + " by its field");
        }
    }
}
