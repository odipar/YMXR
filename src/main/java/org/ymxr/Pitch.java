package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dtx.Table;
import org.jspecify.annotations.Nullable;
import org.ymxs.Tunes;
import org.ymxs.YMXS;

/**
 * The pitch block of a tune (SPEC.md 3.7): the two scales, the pairs of an
 * effect and a pitch source, and the detunes.
 *
 * <pre>
 *   offset  bytes  what it is
 *   0       8      the scale of pitchToneA to pitchToneC
 *   8       8      that of pitchBuzzer
 *   16      2      N, the number of pairs
 *   18      2      0, and in a bound tune the size of the block
 *   20      8N     the pairs, those of a source next to each other: the
 *                  effect, the source, the target less 31, the number of
 *                  levels; a word with the offset of its list from the first
 *                  byte of the block; and a word with the number of detunes in
 *                  that list, and in version 18 two flags above it
 *           ..     the lists: a word for each detune, its offset from the
 *                  first byte of the list
 *           ..     the detunes: a word for each level
 * </pre>
 *
 * <p>In a detune the first word is the distance of the highest level from the
 * note, in bytes of the scale. Each other word is that of the next lower
 * level from the level before it.
 *
 * @param scales the scale of the tones and that of the buzzer
 * @param pairs the pairs, those of a source next to each other
 * @param lists the lists of detunes, each with indexes in {@code detunes}
 * @param detunes the detunes: entry v is the distance of level v from the
 *     note, in entries of the scale
 */
record Pitch(List<Pitch.Scale> scales, List<Pitch.Pair> pairs, List<List<Integer>> lists,
             List<List<Integer>> detunes) {

    /** The number of pitch columns: for each effect the number of a detune,
     *  and the note in a high and a low byte (SPEC.md 1.14). */
    static final int COLUMNS = 12;

    /** The high byte of a note has the set bit, the coarse bit and the high
     *  bits of the entry (SPEC.md 1.14). */
    static final int SET = 0x80;
    static final int COARSE = 0x40;
    static final int HIGH = 0x3F;

    /** The first pitch target, {@code pitchToneA}, and the last one,
     *  {@code pitchBuzzer}. 32 and 33 are {@code pitchToneB} and
     *  {@code pitchToneC}, and YMXS has 28 to 30 for a voice with a sync
     *  (SPEC.md 2.1). */
    static final int TARGET = 31;
    static final int BUZZER = 34;

    /** The highest number of rows of a pitch source, and that of its levels. A
     *  row for {@code pitchBuzzer} has its level in three bits, so there are
     *  at most half as many (SPEC.md 3.7). */
    static final int ROWS = 64;
    static final int LEVELS = 16;

    /** The size of a pitch block without its pairs, lists and detunes, and
     *  that of a pair (SPEC.md 3.7). */
    static final int HEAD = 24;
    static final int PAIR = 8;

    /** The flags of a pair in version 18, above the number of its detunes in
     *  the word at 6 (SPEC.md 3.7). */
    private static final int CUTS = 0x8000;
    private static final int WAITS = 0x4000;
    private static final int AGAIN = 0x2000;

    /** The highest number of entries of a scale. The play call reads an entry
     *  at a signed word of bytes. */
    static final int ENTRIES = 16384;

    /** The highest number of detunes in a list, whose numbers are a byte. */
    static final int DETUNES = 256;

    /** The highest offset of a detune from the first byte of its list, which
     *  the player adds as a signed word (SPEC.md 3.7.4). */
    private static final int REACH = 32767;

    /** The largest size of a block, whose offsets are words (SPEC.md
     *  3.7.1). */
    private static final int BYTES = 0xFFFF;

    /** The highest period of entry 0, times 65,536, of each of the scales. The
     *  first one is the highest whose entry 0 fits the twelve bits of a tone
     *  period (YMXS, SPEC.md 1.11). */
    static final List<Integer> PERIODS = List.of(268_402_687, Integer.MAX_VALUE);

    /** The block of a tune without pitch sources. */
    static final Pitch NONE = new Pitch(List.of(new Scale(0, 0, 0), new Scale(0, 0, 0)),
            List.of(), List.of(), List.of());

    /**
     * The periods of the pitch targets, in equal steps of pitch. Entry k is
     * that of entry 0 times 2^(-k / octave), rounded (SPEC.md 3.7).
     *
     * <pre>
     *   offset  bytes  what it is
     *   0       4      the period of entry 0, times 65,536
     *   4       2      the number of entries, or 0 if no source uses the scale
     *   6       2      the number of entries in an octave, 128 times a power of
     *                  two
     * </pre>
     */
    record Scale(int period, int entries, int octave) {

        /** The period of each entry, with the calculation of YMXS (SPEC.md
         *  3.7). */
        int[] periods() {
            return Tunes.periods(new YMXS.Scale(period, octave), entries);
        }
    }

    /**
     * A pitch source on an effect. The player has a tick handler for each of
     * its rows. {@code list} is the index of the list with its detunes.
     *
     * <p>{@code cuts}, {@code waits} and {@code again} are for version 18 alone.
     * {@code cuts} means that the effect plays the source under a cut, that a
     * deferred start of the source is in a row, or that such a start of any
     * source waits while this one runs. {@code waits} is that last case alone,
     * and {@code again} the case that the start is one of the same pair.
     */
    record Pair(int effect, int source, int target, int levels, int list, boolean cuts,
                boolean waits, boolean again) {

        /** A pair without the flags. */
        Pair(int effect, int source, int target, int levels, int list) {
            this(effect, source, target, levels, list, false, false, false);
        }

        /** The bytes before the rows of a chain in version 18. {@code row} is the
         *  size of a handler. */
        private int head(int row) {
            return !cuts ? row : waits ? WAIT_HEAD : CUT_HEAD;
        }
    }

    Pitch {
        scales = List.copyOf(scales);
        pairs = List.copyOf(pairs);
        lists = lists.stream().map(List::copyOf).toList();
        detunes = detunes.stream().map(List::copyOf).toList();
    }

    /** Whether the block has no pairs. */
    boolean empty() {
        return pairs.isEmpty();
    }

    /** Whether a target is a pitch target. */
    static boolean is(int target) {
        return target >= TARGET && target <= BUZZER;
    }

    /** The scale of a pitch target. */
    Scale scale(int target) {
        return scales.get((target - TARGET) / 3);
    }

    /** The pair of this effect and this source, or null. */
    @Nullable Pair pair(int effect, int source) {
        for (Pair one : pairs) {
            if (one.effect() == effect && one.source() == source) {
                return one;
            }
        }
        return null;
    }

    /** Whether source {@code s} is a pitch source, for which the block has a
     *  pair. */
    boolean has(int s) {
        return pairs.stream().anyMatch(one -> one.source() == s);
    }

    /** The detune with this number in the list of a pair, or null. */
    @Nullable List<Integer> detune(Pair pair, int number) {
        List<Integer> list = lists.get(pair.list());
        return number < list.size() ? detunes.get(list.get(number)) : null;
    }

    /** Where each list and each detune is in the block, and the size of the
     *  block. */
    private record Places(int[] lists, int[] detunes, int size) {
    }

    private Places places() {
        int here = HEAD + PAIR * pairs.size();
        int[] listAt = new int[lists.size()];
        for (int i = 0; i < listAt.length; i++) {
            listAt[i] = here;
            here += 2 * lists.get(i).size();
        }
        int[] detuneAt = new int[detunes.size()];
        for (int i = 0; i < detuneAt.length; i++) {
            detuneAt[i] = here;
            here += 2 * detunes.get(i).size();
        }
        return new Places(listAt, detuneAt, here);
    }

    /**
     * Returns this block.
     *
     * @throws IllegalArgumentException if the block is larger than its offsets
     *     reach, or if a detune is too far after a list (SPEC.md 3.7)
     */
    Pitch fits() {
        Places places = places();
        if (places.size() > BYTES) {
            throw new IllegalArgumentException("the pitch block of the tune is " + places.size()
                    + " bytes, and a pitch block is " + BYTES + " bytes at most");
        }
        for (int i = 0; i < lists.size(); i++) {
            for (int one : lists.get(i)) {
                int offset = places.detunes()[one] - places.lists()[i];
                if (offset > REACH) {
                    throw new IllegalArgumentException("the pitch block of the tune has a"
                            + " detune " + offset + " bytes after the start of its list, and a"
                            + " list reaches " + REACH + " bytes");
                }
            }
        }
        return this;
    }

    /** The block as in the file (SPEC.md 3.7). */
    byte[] bytes() {
        Places places = places();
        int[] listAt = places.lists();
        int[] detuneAt = places.detunes();
        byte[] out = new byte[places.size()];
        for (int i = 0; i < scales.size(); i++) {
            Scale one = scales.get(i);
            Tune.putLong(out, 8 * i, one.period());
            Tune.putWord(out, 8 * i + 4, one.entries());
            Tune.putWord(out, 8 * i + 6, one.octave());
        }
        Tune.putWord(out, 16, pairs.size());
        for (int i = 0; i < pairs.size(); i++) {
            Pair one = pairs.get(i);
            int at = HEAD + PAIR * i;
            out[at] = (byte) one.effect();
            out[at + 1] = (byte) one.source();
            out[at + 2] = (byte) (one.target() - TARGET);
            out[at + 3] = (byte) one.levels();
            Tune.putWord(out, at + 4, listAt[one.list()]);
            Tune.putWord(out, at + 6, lists.get(one.list()).size()
                    | (one.cuts() ? CUTS : 0) | (one.waits() ? WAITS : 0)
                    | (one.again() ? AGAIN : 0));
        }
        for (int i = 0; i < listAt.length; i++) {
            for (int k = 0; k < lists.get(i).size(); k++) {
                Tune.putWord(out, listAt[i] + 2 * k, detuneAt[lists.get(i).get(k)] - listAt[i]);
            }
        }
        for (int i = 0; i < detuneAt.length; i++) {
            List<Integer> one = detunes.get(i);
            int from = 0;
            for (int k = 0; k < one.size(); k++) {
                int entry = one.get(one.size() - 1 - k);
                Tune.putWord(out, detuneAt[i] + 2 * k, 2 * (entry - from));
                from = entry;
            }
        }
        return out;
    }

    /** Whether an octave of a scale can have this number of entries, 128 times
     *  a power of two. */
    private static boolean isOctave(int entries) {
        return entries >= 128 && entries <= ENTRIES && (entries & entries - 1) == 0;
    }

    /**
     * Reads the block at {@code at}, which ends before {@code end}, in a file
     * with this number of sources (SPEC.md 3.3.4, 3.7). {@code cuts} is true if
     * its pairs can have flags.
     */
    static Pitch read(byte[] file, long at, long end, int sources, boolean cuts) {
        if (at < 0 || at + HEAD > end || end > file.length) {
            throw outside(at);
        }
        byte[] block = Arrays.copyOfRange(file, (int) at, (int) end);
        List<Scale> scales = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            Scale one = new Scale(Tune.getLong(block, 8 * i), Tune.getWord(block, 8 * i + 4),
                    Tune.getWord(block, 8 * i + 6));
            if (one.entries() > ENTRIES || one.entries() > 0 && !isOctave(one.octave())) {
                throw new IllegalArgumentException("scale " + (i + 1) + " of the pitch block has "
                        + one.entries() + " entries, " + one.octave() + " in an octave: a scale"
                        + " has at most " + ENTRIES + ", and an octave 128 times a power of two");
            }
            if (one.entries() > 0 && (one.period() < 1 || one.period() > PERIODS.get(i))) {
                throw new IllegalArgumentException("scale " + (i + 1) + " of the pitch block has"
                        + " a period of " + Integer.toUnsignedLong(one.period()) + " for entry 0:"
                        + " it has 1 to " + PERIODS.get(i) + ", which is 65536 times the period");
            }
            scales.add(one);
        }
        int count = Tune.getWord(block, 16);
        if (HEAD + PAIR * count > block.length) {
            throw outside(at);
        }
        if (count == 0) {
            throw new IllegalArgumentException("the pitch block has 0 pairs, and it has 1 at"
                    + " least");
        }
        List<Pair> pairs = new ArrayList<>();
        List<List<Integer>> lists = new ArrayList<>();
        List<List<Integer>> detunes = new ArrayList<>();
        Map<List<Integer>, Integer> listAt = new HashMap<>();
        Map<List<Integer>, Integer> detuneAt = new HashMap<>();
        for (int i = 1; i <= count; i++) {
            int one = HEAD + PAIR * (i - 1);
            Pair pair = new Pair(block[one] & 0xFF, block[one + 1] & 0xFF,
                    TARGET + (block[one + 2] & 0xFF), block[one + 3] & 0xFF, 0);
            check(pair, pairs, scales, sources);
            int from = Tune.getWord(block, one + 4);
            int size = Tune.getWord(block, one + 6);
            int flags = cuts ? size & (CUTS | WAITS | AGAIN) : 0;
            size -= flags;
            if (from + 2 * size > block.length || size < 1 || size > DETUNES) {
                throw new IllegalArgumentException("the list of pair " + i + " is " + size
                        + " detunes at " + from + " of the pitch block, and it is 1 to " + DETUNES
                        + " inside the block");
            }
            List<Integer> list = new ArrayList<>();
            for (int k = 0; k < size; k++) {
                int offset = Tune.getWord(block, from + 2 * k);
                if (offset > REACH) {
                    throw new IllegalArgumentException("detune " + k + " of pair " + i + " is "
                            + offset + " bytes after the start of its list, and a list reaches "
                            + REACH + " bytes");
                }
                int detune = from + offset;
                if (detune + 2 * pair.levels() > block.length) {
                    throw new IllegalArgumentException("detune " + k + " of pair " + i
                            + " is outside the pitch block");
                }
                List<Integer> key = List.of(detune, pair.levels());
                if (!detuneAt.containsKey(key)) {
                    detuneAt.put(key, detunes.size());
                    Integer[] entries = new Integer[pair.levels()];
                    int here = 0;
                    for (int v = 0; v < entries.length; v++) {
                        here += Tune.getWord(block, detune + 2 * v);
                        if ((here & 1) != 0) {
                            throw new IllegalArgumentException("detune " + k + " of pair " + i
                                    + " has an odd distance");
                        }
                        entries[entries.length - 1 - v] = (short) here / 2;
                    }
                    detunes.add(List.of(entries));
                }
                list.add(detuneAt.get(key));
            }
            List<Integer> key = List.of(from, size, pair.levels());
            if (!listAt.containsKey(key)) {
                listAt.put(key, lists.size());
                lists.add(list);
            }
            pairs.add(new Pair(pair.effect(), pair.source(), pair.target(), pair.levels(),
                    listAt.get(key), (flags & CUTS) != 0, (flags & WAITS) != 0,
                    (flags & AGAIN) != 0));
        }
        return new Pitch(scales, pairs, lists, detunes).fits();
    }

    static IllegalArgumentException outside(long at) {
        return new IllegalArgumentException("the pitch block at " + at + " is outside the file");
    }

    /** Checks the next pair of a block, which comes after {@code pairs}. The
     *  pairs of a source share the code that writes the periods of a note, so
     *  they are next to each other. */
    private static void check(Pair pair, List<Pair> pairs, List<Scale> scales, int sources) {
        int number = pairs.size() + 1;
        if (pair.effect() > 3 || pair.source() < 1 || pair.source() > sources) {
            throw new IllegalArgumentException("pair " + number + " of the pitch block is effect "
                    + pair.effect() + " and source " + pair.source() + ", and it is an effect of 0"
                    + " to 3 and a source of 1 to " + sources);
        }
        boolean buzzer = pair.target() == BUZZER;
        if (!is(pair.target()) || pair.levels() < 2
                || pair.levels() > (buzzer ? LEVELS / 2 : LEVELS)) {
            throw new IllegalArgumentException("pair " + number + " of the pitch block is target "
                    + pair.target() + " with " + pair.levels() + " levels, and it is 31 to 33 with"
                    + " 2 to 16, or 34 with 2 to 8");
        }
        if (scales.get((pair.target() - TARGET) / 3).entries() == 0) {
            throw new IllegalArgumentException("pair " + number + " of the pitch block is target "
                    + pair.target() + ", whose scale has 0 entries");
        }
        for (int i = 1; i < number; i++) {
            Pair one = pairs.get(i - 1);
            if (one.source() == pair.source() && one.effect() == pair.effect()) {
                throw new IllegalArgumentException("pairs " + i + " and " + number + " of the"
                        + " pitch block are both effect " + pair.effect() + " and source "
                        + pair.source());
            }
        }
        for (int i = 1; i < number; i++) {
            Pair one = pairs.get(i - 1);
            if (one.source() == pair.source() && (one.levels() != pair.levels()
                    || (one.target() == BUZZER) != buzzer
                    || pairs.get(number - 2).source() != pair.source())) {
                throw new IllegalArgumentException("pairs " + i + " and " + number + " of the"
                        + " pitch block are both source " + pair.source() + ": the pairs of a"
                        + " source are next to each other, with one number of levels and one"
                        + " scale");
            }
        }
    }

    /** The parts of the workspace of a pitch block, as in 68k/player/pitch.S:
     *  the bytes of a handler for a tone and of one for the buzzer, those of
     *  the record of a pair, and the addresses of the pairs of a source.
     *  {@code CUT_RECORD_BYTES} is the record of a pair in version 18. */
    static final int ROW_BYTES = 32;
    static final int SHAPE_ROW_BYTES = 64;
    static final int RECORD_BYTES = 44;
    static final int CUT_RECORD_BYTES = 68;
    static final int SOURCE_BYTES = 16;

    /** The bytes before the rows of a chain in version 18: for a pair with
     *  {@code cuts}, and for one with {@code waits} too. Without these flags
     *  they are those of a handler. */
    private static final int CUT_HEAD = 128;
    private static final int WAIT_HEAD = 192;

    /** The bytes that the player needs in its workspace for the scales, the
     *  sources and the pairs. {@code cuts} is true for version 18, where a
     *  chain has more bytes before its rows, and a pair with {@code again} has
     *  a chain more. A chain that would cross a multiple of 65,536 begins at it
     *  instead. For each of these there is room for the longest chain once
     *  more, and that room is counted too: with n of them the bytes are fewer
     *  than n times 65,536. */
    int room(List<Table> sources, boolean cuts) {
        int room = Tune.align(2 * (scales.get(0).entries() + scales.get(1).entries()));
        int longest = 0;
        int last = 0;
        for (Pair pair : pairs) {
            boolean buzzer = pair.target() == BUZZER;
            int[] levels = levels(sources.get(pair.source() - 1), pair.target());
            int row = buzzer ? SHAPE_ROW_BYTES : ROW_BYTES;
            if (pair.source() != last) {
                last = pair.source();
                room += SOURCE_BYTES + parts(levels, pair.levels(), buzzer);
            }
            int chain = row * levels.length + (cuts ? pair.head(row) : 0);
            room += row - 2 + (pair.again() ? 3 : 2) * chain
                    + (cuts ? CUT_RECORD_BYTES : RECORD_BYTES);
            longest = Math.max(longest, chain);
        }
        return Tune.align(room + longest * (room / ((1 << 16) - longest) + 1));
    }

    /** The levels of a source for this pitch target, without the marker. A row
     *  for {@code pitchBuzzer} has its level above the shape. */
    static int[] levels(Table source, int target) {
        byte[] rows = source.column(0);
        int[] out = new int[rows.length];
        for (int i = 0; i < out.length; i++) {
            int level = rows[i] & 0x7F;
            out[i] = target == BUZZER ? level >> 4 : level;
        }
        return out;
    }

    /** The bytes of the parts that the pairs of a source share: its levels
     *  with three more, the list of the rows, the fill and the short fill.
     *  {@code levels} has the level of each row, and {@code count} is the
     *  number of levels of the pairs, of which some can be without a row.
     *
     *  <p>In a tone source with one level, row 0 writes the period in each
     *  pass. */
    static int parts(int[] levels, int count, boolean buzzer) {
        int units = levels.length * (buzzer ? SHAPE_ROW_BYTES / ROW_BYTES : 1);
        int size = ((levels.length + 4) & ~1) + 4 + 4 * units;
        Map<Integer, Integer> halves = new HashMap<>();
        Set<List<Integer>> steps = new HashSet<>();
        boolean one = Arrays.stream(levels).distinct().count() == 1;
        for (int row = 0; row < levels.length; row++) {
            int level = levels[row];
            int last = levels[(row + levels.length - 1) % levels.length];
            if (last != level || buzzer || one && row == 0) {
                halves.merge(level, 1, Integer::sum);
                size += 8;                      // the two halves of the row, in the fill
            }
            if (last == level) {
                continue;
            }
            size += 4;                          // its change
            int low = Math.min(level, last);
            int high = Math.max(level, last);
            if (!steps.add(List.of(low, high))) {
                continue;
            }
            size += 4 + 6;                      // the comparison, and the test of its bit
            if (buzzer) {
                size += 2;
            }
            if (high - low > 1) {
                size += 4;
            }
        }
        for (int rows : halves.values()) {
            size += 4 + 2;                      // the period, in the fill and the short fill
            size += rows == 1 ? 4 : 2 + 4 * rows;
        }
        size += (4 + 4) * (count - halves.size());      // a level without a row
        for (int left = steps.size(); left > 0; left -= 16) {
            size += 22;                         // the mask of a group of comparisons
            if (left < 16 && left != 8) {
                size += 2;                      // its shift
            }
        }
        return size + 4 + 2 + 2;                // the list for the caller, and the two returns
    }
}
