package org.ymxr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.dtx.Table;

/**
 * The linker (doc/LINKER.md). It makes a smaller core for one set of tunes:
 * it leaves out the pieces of each block that the set does not need, and
 * corrects every value that refers across a removed piece.
 */
final class Link {

    /** The kinds of tick handler with a block. The general handler does not
     *  have one, because it is part of the block of each effect. Its start
     *  is in the blocks {@code general0} to {@code general3}. */
    static final List<String> KINDS = List.of("square", "one", "counted", "two", "three",
            "envelope", "countedthree", "synced");

    /** The kinds of tick handler with a lookup (68k/player/lookup_kinds.S),
     *  in this order: general, counted, two columns, noise, buzzer, voice,
     *  counted with two columns, counted for noise, counted for the buzzer,
     *  and counted for a voice. */
    static final List<String> LOOKUPS = List.of("lk", "lc", "lt", "ln", "lb", "lv", "le", "lf", "lg", "lh");

    /** The tests that the head of an effect can have besides the one of the
     *  source column. Each is a block without code, such as {@code target0}.
     *  The mask for its name marks, for init of the player, the effects that
     *  need it (68k/player/tables.S, ymxr_k_target). */
    static final List<String> TESTS = List.of("target", "control", "count");

    /** The blocks for the rows of a short loop, each with a number for the
     *  effect: {@code four} has the handlers of rows 2 and 3, {@code eight}
     *  those of rows 4 to 7, and so on (68k/player/ticks.S, ROWS). Rows 0 and
     *  1 have those of a square. */
    static final List<String> ROWS = List.of("four", "eight", "twelve", "sixteen");

    /** The pieces with the start and the remap of a square. A link with short
     *  loops has other pieces for both, in the blocks {@code loop} and
     *  {@code loop0} to {@code loop3} (68k/player/loops.S). */
    static final Set<String> SQUARE_STARTS = Set.of("square0_3", "square1_3", "square2_3",
            "square3_3", "lookup_8", "lookup_10");

    /** The names of all blocks, in the order of doc/LINKER.md, which has a
     *  description of each. A handler kind has a block for its loop in init,
     *  and one for its handler on each effect. */
    static final List<String> BLOCKS = blocks();

    private static List<String> blocks() {
        List<String> all = new ArrayList<>();
        for (String kind : KINDS) {
            all.add(kind);
            for (int i = 0; i < 4; i++) {
                all.add(kind + i);
            }
        }
        all.add("loop");
        for (int i = 0; i < 4; i++) {
            all.add("loop" + i);
        }
        for (String rows : ROWS) {
            for (int i = 0; i < 4; i++) {
                all.add(rows + i);
            }
        }
        for (int i = 0; i < 4; i++) {
            all.add("general" + i);
        }
        all.add("several");
        for (int i = 0; i < 4; i++) {
            all.add("effect" + i);
        }
        all.add("effects");
        for (String test : TESTS) {
            for (int i = 0; i < 4; i++) {
                all.add(test + i);
            }
        }
        for (String part : List.of("map", "defer", "rate", "ratesync")) {
            for (int i = 0; i < 4; i++) {
                all.add(part + i);
            }
        }
        all.add("cut");
        for (int i = 0; i < 4; i++) {
            all.add("cut" + i);
        }
        all.add("lookup");
        for (String kind : LOOKUPS) {
            all.add(kind);
            for (int i = 0; i < 4; i++) {
                all.add(kind + i);
            }
        }
        all.add("copy");
        all.add("copydefer");
        all.add("sync");
        all.add("copysync");
        all.add("copysyncdefer");
        all.add("claims");
        for (int i = 0; i < 4; i++) {
            all.add("claim" + i);
        }
        all.add("claimsync");
        all.add("claimcopysync");
        all.add("pitch");
        for (int i = 0; i < 4; i++) {
            all.add("pitch" + i);
        }
        all.add("pitchcut");
        for (int i = 0; i < 4; i++) {
            all.add("pitchcut" + i);
        }
        all.add("pitchwait");
        for (int i = 0; i < 4; i++) {
            all.add("pitchwait" + i);
        }
        all.add("buzzer");
        for (int i = 0; i < 4; i++) {
            all.add("buzzer" + i);
        }
        all.add("buzzercopy");
        all.add("change");
        all.add("wide");
        all.add("recut");
        all.add("align");
        return List.copyOf(all);
    }

    private Link() {
    }

    /** Whether a set with these effects can be linked, which is always so. */
    static boolean links(boolean defers, boolean maps) {
        return true;
    }

    /**
     * The blocks that a set of tunes needs. A block is needed if one tune
     * needs it:
     * <ul>
     * <li>{@code effects} if it uses any effect, and {@code effect0} to
     *     {@code effect3} for each effect that it uses
     * <li>{@code target0} to {@code count3} for the tests that the head of an
     *     effect needs
     * <li>{@code map0} to {@code map3} for each effect with a mapping or a
     *     cut, and {@code defer0} to {@code defer3} for each effect with a
     *     deferred start
     * <li>{@code rate0} to {@code rate3} for each effect that can have
     *     another prescaler and another count in one row while its timer
     *     runs, and {@code ratesync0} to {@code ratesync3} if a tune of the
     *     set also syncs a voice or writes R13 with that effect
     * <li>{@code buzzer}, and {@code buzzer0} to {@code buzzer3}, for each
     *     effect whose ticks write R13, if a row stops it or changes its
     *     timer beside R13 ({@code ramps}), and {@code buzzercopy} if a tune of
     *     the set also copies from frame
     * <li>for each source that an effect starts, the handler of its kind on
     *     that effect, and the loop of init for that kind
     * <li>{@code several} if it starts a source that is counted or has
     *     several columns
     * <li>{@code lookup} if it has transformations, with the handlers of the
     *     lookup kinds that it uses
     * <li>{@code cut}, and {@code cut0} to {@code cut3}, for each effect that
     *     cuts a source, with the counted handlers that this needs
     * <li>{@code copy} for copy from frame, with {@code copydefer} if an
     *     effect with it also has a deferred start, and {@code sync} for
     *     syncs, with {@code copysync} if it has both, and
     *     {@code copysyncdefer} if it has all three
     * <li>{@code claims} for a claim list, {@code claim0} to {@code claim3}
     *     for the effects in it, and {@code claimsync} and
     *     {@code claimcopysync} if it also has syncs, or syncs and copy from
     *     frame
     * <li>{@code pitch} for a pitch source, and {@code pitch0} to
     *     {@code pitch3} for the effects that start one. Its tick handlers are
     *     in the workspace
     * <li>{@code pitchcut} in a tune with a cut or a deferred start on a pitch
     *     source, and {@code pitchcut0} to {@code pitchcut3} for each effect
     *     that has one
     * <li>{@code general0} to {@code general3} for each effect that starts a
     *     source on the general handler
     * <li>{@code pitchwait}, and {@code pitchwait0} to {@code pitchwait3} for
     *     each effect with a deferred start and with a pitch source that has a
     *     cut or such a start
     * </ul>
     *
     * <p>{@code align}, the padding before the second bank of handlers, is
     * always needed.
     */
    static Set<String> blocks(List<TuneFile> tunes) {
        return blocks(tunes, 0, false);
    }

    /**
     * The same, for a player in which these effects have a handler for each
     * row of a short loop ({@link Loops#effects}). It also needs:
     * <ul>
     * <li>{@code loop}, and {@code loop0} to {@code loop3} for each effect
     *     that starts a short loop or a square
     * <li>for each effect with handlers for its short loops, the handlers of
     *     a square, and the blocks of {@link #ROWS} up to its last row
     * <li>{@code general0} to {@code general3} for each effect that is used
     * </ul>
     *
     * <p>{@code buffered} is true for a core with a ring whose slots have
     * code, one without deferred starts. A tune with cuts can then need a
     * counted handler because of a cut in another tune ({@link #counted}).
     * Three blocks are only for such a core: {@code change} if a row changes a
     * timer that can run ({@link #changes}), {@code wide}, the writers for
     * several columns, with {@code several} or {@code synced}, and
     * {@code recut}, the writers and the lists for cuts, if a tune has the cut
     * columns.
     */
    static Set<String> blocks(List<TuneFile> tunes, int loops, boolean buffered) {
        Set<String> needed = new LinkedHashSet<>();
        needed.add("align");
        // the effects that any tune of the set cuts
        int cuts = 0;
        for (TuneFile tune : tunes) {
            for (int i = 0; i < 4; i++) {
                if ((tune.effects() & 1 << i) != 0 && cuts(tune, i)) {
                    cuts |= 1 << i;
                }
            }
        }
        boolean maps = tunes.stream().anyMatch(Sndh::maps);
        // with the ring these start some more sources on the counted handler
        int cutting = buffered ? cuts : 0;
        for (TuneFile tune : tunes) {
            if (buffered && Columns.cuts(tune.effects())) {
                needed.add("recut");
            }
            if (buffered && Columns.pitchCuts(tune.effects())) {
                needed.add("cut"); // the model reads the rows of a cut
            }
            if (tune.version() == Tune.VERSION || Columns.maps(tune.effects())) {
                needed.add("lookup");
            }
            boolean claims = !tune.claims().empty();
            if (Columns.syncs(tune.effects())) {
                needed.add("sync");
                if (tune.copies()) {
                    needed.add("copysync");
                }
                // with a claim list, the tests of a sync use the select masks
                if (claims) {
                    needed.add("claimsync");
                    if (tune.copies()) {
                        needed.add("claimcopysync");
                    }
                }
            }
            // the claim list, and the code to claim and restore the timer of
            // each effect in it (doc/claims.md 4.4)
            if (claims) {
                needed.add("claims");
                for (int i = 0; i < 4; i++) {
                    if ((tune.claims().effects() & 1 << i) != 0) {
                        needed.add("claim" + i);
                    }
                }
            }
            // the pitch block of a file can also have a pair that is not
            // started
            for (Pitch.Pair pair : tune.pitch().pairs()) {
                int i = pair.effect();
                needed.addAll(List.of("pitch", "pitch" + i, "effects", "effect" + i));
                if (Columns.pitchCuts(tune.effects())) {
                    needed.add("pitchcut");
                }
                if (pair.cuts()) {
                    needed.add("pitchcut" + i);
                }
                if (pair.cuts() && defers(tune, i)) {
                    needed.addAll(List.of("pitchwait", "pitchwait" + i));
                }
            }
            for (String lookup : lookups(tune, loops)) {
                needed.add(lookup);
                needed.add(lookup.substring(0, 2));
            }
            needed.addAll(counted(tune, cutting));
            for (int i = 0; i < 4; i++) {
                if ((tune.effects() & 1 << i) == 0) {
                    continue;
                }
                needed.add("effect" + i);
                needed.add("effects");
                if (loops != 0) {
                    needed.add("general" + i);
                }
                if (buffered && changes(tune, i, maps)) {
                    needed.add("change");
                }
                for (String test : tests(tune, i, (cuts & 1 << i) != 0)) {
                    needed.add(test + i);
                }
                if (cuts(tune, i)) {
                    needed.add("cut" + i);
                    needed.add("map" + i);
                }
                if ((cuts & 1 << i) != 0 && cutsOther(tune, i)) {
                    needed.add("cut");
                }
                if (Columns.maps(tune.effects()) && sets(tune, tune.mapping(i), 0)) {
                    needed.add("map" + i);
                }
                if (defers(tune, i)) {
                    needed.add("defer" + i);
                }
                if (rates(tune, i)) {
                    needed.add("rate" + i);
                }
                for (int target : copies(tune, i)) {
                    // Copy from frame uses the counted handler for the number
                    // of columns of its target. The start of several columns
                    // has the tables with which it is found (copy.S).
                    needed.add("copy");
                    String kind = copyKind(target);
                    needed.add(kind);
                    needed.add(kind + i);
                    needed.add("several");
                    if (defers(tune, i)) {
                        needed.add("copydefer");
                        if (Columns.syncs(tune.effects())) {
                            needed.add("copysyncdefer");
                        }
                    }
                }
                Map<Integer, Set<Integer>> targets = targets(tune, i);
                if (ramps(tune, i)) {
                    needed.add("buzzer");
                    needed.add("buzzer" + i);
                }
                for (int s : started(tune, i)) {
                    Table source = tune.sources().get(s - 1);
                    boolean counted = tune.counted().get(s - 1);
                    boolean looped = (loops & 1 << i) != 0 && Loops.in(tune, s);
                    String kind = looped ? "square" : kind(source, counted);
                    Set<Integer> on = targets.getOrDefault(s, Set.of());
                    // a sync target has one handler for all kinds of source
                    // (start.S, ymxr_widestart), and the handlers of a pitch
                    // target are in the workspace
                    if (on.stream().anyMatch(n -> n >= Columns.SYNC_TARGET && !Pitch.is(n))) {
                        needed.add("synced");
                        needed.add("synced" + i);
                    }
                    boolean other = on.stream().anyMatch(n -> n < Columns.SYNC_TARGET);
                    // init tags each short loop as a square, so an effect without
                    // the handlers for short loops needs the test of LP_MOST
                    if (loops != 0 && other && Loops.in(tune, s)) {
                        needed.add("loop" + i);
                    }
                    if (kind.equals("general") && other) {
                        needed.add("general" + i);
                    }
                    if (KINDS.contains(kind) && other) {
                        needed.add(kind);
                        needed.add(kind + i);
                        if (loops != 0 && kind.equals("square")) {
                            needed.add("loop");
                            needed.add("loop" + i);
                        }
                        for (int k = 0; looped && 4 * k < source.rows(); k++) {
                            needed.add(ROWS.get(k) + i);
                        }
                    }
                    if (counted || source.columns() > 1) {
                        needed.add("several");
                    }
                }
            }
        }
        // every tune of the set runs the code of rate, so its test is needed
        // if any of them starts the timer of the effect with a sync, or with a
        // restart of the envelope
        for (int i = 0; i < 4; i++) {
            if (needed.contains("rate" + i)
                    && (needed.contains("synced" + i) || needed.contains("buzzer" + i))) {
                needed.add("ratesync" + i);
            }
        }
        if (needed.contains("buzzer") && needed.contains("copy")) {
            needed.add("buzzercopy");
        }
        if (buffered && (needed.contains("several") || needed.contains("synced"))) {
            needed.add("wide");
        }
        Set<String> ordered = new LinkedHashSet<>();
        for (String block : BLOCKS) {
            if (needed.contains(block)) {
                ordered.add(block);
            }
        }
        return ordered;
    }

    /** The kind of handler that copy from frame uses on a target (copy.S). It
     *  is a counted one, with one row for each pass, since a value from the
     *  frame does not have a marker. */
    static String copyKind(int target) {
        if (target >= Columns.SYNC_TARGET) {
            return "synced";
        }
        return switch (copyColumns(target)) {
            case 1 -> "counted";
            case 2 -> "envelope";
            default -> "countedthree";
        };
    }

    /** The kind of lookup handler that copy from frame uses on a target with
     *  a transformation: the counted one for the columns of the target. */
    static String copyLookup(int target) {
        return countedLookup(copyColumns(target), target);
    }

    /** The number of columns of copy from frame on a target, one for each
     *  register. */
    static int copyColumns(int target) {
        return target < 14 ? 1 : target >= 17 && target <= 21 && target != 20 ? 3 : 2;
    }

    /** The targets on which effect {@code i} starts copy from frame (SPEC.md
     *  3.1.7). The target of a start is found as in {@link #targets}. */
    static Set<Integer> copies(TuneFile tune, int i) {
        Set<Integer> out = new LinkedHashSet<>();
        if (!tune.copies()) {
            return out;
        }
        Table table = tune.table();
        int t = Columns.EFFECT + 4 * i;
        byte[] targets = table.column(t);
        byte[] sources = table.column(t + 1);
        int kept = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int r = pass == 0 ? 0 : table.repeat(); r < table.rows(); r++) {
                int target = targets[r] & 0xFF;
                if ((target & 0x80) != 0) {
                    kept = target & 0x7F;
                }
                if ((sources[r] & 0xFF) == (0x80 | tune.count())) {
                    out.add(kept);
                }
            }
        }
        return out;
    }

    /** For each source with a table that effect {@code i} starts, the targets
     *  on which it is started. The target of a start is the last that a row
     *  set, also in the pass before, or 0 if no row has set one yet. */
    static Map<Integer, Set<Integer>> targets(TuneFile tune, int i) {
        Map<Integer, Set<Integer>> out = new java.util.HashMap<>();
        Table table = tune.table();
        int t = Columns.EFFECT + 4 * i;
        byte[] targets = table.column(t);
        byte[] sources = table.column(t + 1);
        int kept = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int r = pass == 0 ? 0 : table.repeat(); r < table.rows(); r++) {
                int target = targets[r] & 0xFF;
                if ((target & 0x80) != 0) {
                    kept = target & 0x7F;
                }
                int s = sources[r] & 0xFF;
                if ((s & 0x80) != 0 && (s & 0x7F) > 0 && (s & 0x7F) <= tune.sources().size()) {
                    out.computeIfAbsent(s & 0x7F, k -> new LinkedHashSet<>()).add(kept);
                }
            }
        }
        return out;
    }

    /**
     * The {@link #TESTS} that the head of effect {@code i} needs. The test of
     * the source finds every row that sets it. So the others only depend on
     * the rows that leave it unset:
     * <ul>
     * <li>{@code target} if such a row sets the target, or the cut in a player
     *     with the code for it, which {@code cut} is ({@link #cuts})
     * <li>{@code control} if such a row sets the mapping, or the control
     *     column without a count
     * <li>{@code count} if such a row has a count
     * </ul>
     */
    static Set<String> tests(TuneFile tune, int i, boolean cut) {
        Table table = tune.table();
        int t = Columns.EFFECT + 4 * i;
        byte[] none = new byte[table.rows()];
        byte[] mappings = Columns.maps(tune.effects()) ? table.column(tune.mapping(i)) : none;
        byte[] cuts = cut && Columns.cuts(tune.effects()) ? table.column(tune.cut(i)) : none;
        byte[] targets = table.column(t);
        byte[] sources = table.column(t + 1);
        byte[] controls = table.column(t + 2);
        byte[] counts = table.column(t + 3);
        Set<String> out = new LinkedHashSet<>();
        for (int r = 0; r < table.rows(); r++) {
            if ((sources[r] & 0x80) != 0) {
                continue;
            }
            if (((targets[r] | cuts[r]) & 0x80) != 0) {
                out.add("target");
            }
            if ((mappings[r] & 0x80) != 0 || (controls[r] & 0x80) != 0 && counts[r] == 0) {
                out.add("control");
            }
            if (counts[r] != 0) {
                out.add("count");
            }
        }
        return out;
    }

    /** Whether effect {@code i} needs the code for its cut column: the tune has
     *  cut columns, and a row sets that of this effect. The code of a pitch
     *  source also reads the column, at a start and with a note
     *  (68k/player/pitch_cut.S). So an effect that only starts pitch sources
     *  needs this code in three cases: it defers a start, the tune claims its
     *  timer, or another row sets the column. */
    static boolean cuts(TuneFile tune, int i) {
        return Columns.cuts(tune.effects()) && sets(tune, tune.cut(i), 0)
                && (!Columns.pitchCuts(tune.effects()) || startsOther(tune, i) || defers(tune, i)
                || (tune.claims().effects() & 1 << i) != 0 || cutAlone(tune, i, false));
    }

    /** Whether effect {@code i}, in a player with the code for its cut column,
     *  can go to the code that the effects share for a cut (68k/player/cut.S).
     *  A pitch source does not use that. It can be another source, or a cut in
     *  a row before the first start, while the timer runs for another
     *  program. */
    private static boolean cutsOther(TuneFile tune, int i) {
        return Columns.cuts(tune.effects())
                && (!Columns.pitchCuts(tune.effects()) || startsOther(tune, i)
                || (tune.claims().effects() & 1 << i) != 0 || cutAlone(tune, i, true));
    }

    /** Whether effect {@code i} starts a source that is not a pitch source. */
    private static boolean startsOther(TuneFile tune, int i) {
        return !copies(tune, i).isEmpty() || targets(tune, i).values().stream()
                .anyMatch(on -> !on.stream().allMatch(Pitch::is));
    }

    /** Whether a row sets the cut column of effect {@code i} without a start
     *  and without a note for a pitch source that runs. With {@code early} that
     *  is only for the rows before the first start of the effect. The tune has
     *  pitch columns. */
    private static boolean cutAlone(TuneFile tune, int i, boolean early) {
        Table table = tune.table();
        byte[] sources = table.column(Columns.EFFECT + 4 * i + 1);
        byte[] cuts = table.column(tune.cut(i));
        byte[] notes = table.column(Columns.pitch(tune.effects()) + 4 + i);
        boolean started = false;
        boolean runs = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int r = pass == 0 ? 0 : table.repeat(); r < table.rows(); r++) {
                if ((sources[r] & 0x80) != 0) {
                    runs = (sources[r] & 0x7F) != 0;
                    started |= runs;
                } else if ((cuts[r] & 0x80) != 0 && !(runs && (notes[r] & 0x80) != 0)
                        && !(early && (started || pass > 0))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a row needs the block {@code buzzer} on the timer of effect
     *  {@code i}, whose ticks write R13 before or after the row (SPEC.md
     *  4.3). One kind of row stops the effect without a control column, and
     *  its stop waits. The other sets R13, with a start or a control column,
     *  and the player writes R11 to R13 at that change (68k/player/buzzer.S).
     *  The effect is on R13 if its last start was on such a target, also in
     *  the pass before. */
    static boolean ramps(TuneFile tune, int i) {
        Table table = tune.table();
        byte[] targets = table.column(Columns.EFFECT + 4 * i);
        byte[] sources = table.column(Columns.EFFECT + 4 * i + 1);
        byte[] controls = table.column(Columns.EFFECT + 4 * i + 2);
        byte[] shapes = table.column(13);
        int kept = 0;
        boolean on = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int r = pass == 0 ? 0 : table.repeat(); r < table.rows(); r++) {
                if ((targets[r] & 0x80) != 0) {
                    kept = targets[r] & 0x7F;
                }
                boolean before = on;
                if ((sources[r] & 0x80) != 0 && (sources[r] & 0x7F) != 0) {
                    on = Columns.shapes(kept);
                }
                boolean stops = (sources[r] & 0xFF) == 0x80 && (controls[r] & 0x80) == 0;
                boolean changes = (shapes[r] & 0x80) != 0
                        && ((sources[r] | controls[r]) & 0x80) != 0;
                if ((before || on) && (stops || changes)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether a row can change the prescaler and the count of effect
     *  {@code i} while its timer runs: one sets both without a timer reset
     *  and without a deferred start, whose tick writes them, and the rows of
     *  the effect have more than one prescaler. The player then writes both
     *  at level 7 (68k/player/effect.S, {@code .both}). */
    static boolean rates(TuneFile tune, int i) {
        byte[] controls = tune.table().column(Columns.EFFECT + 4 * i + 2);
        byte[] counts = tune.table().column(Columns.EFFECT + 4 * i + 3);
        int selects = 0;
        boolean both = false;
        for (int r = 0; r < controls.length; r++) {
            int control = controls[r] & 0xFF;
            if ((control & 0x80) != 0) {
                selects |= 1 << (control & 7);
                both |= (control & (Columns.TIMER_RESET | Columns.DEFERRED)) == 0
                        && (counts[r] != 0 || (control & Columns.COUNT_VALUE) != 0);
            }
        }
        return both && Integer.bitCount(selects) > 1;
    }

    /** Whether a row can change a timer of effect {@code i} that the model of
     *  the buffered player follows, so that the model has to read where the
     *  timer is (68k/player/buffer.S, {@code ymxr_mtake}). That is a start
     *  that does not reset both the timer and the place, and a row without a
     *  start that sets the control column or a count. In a core with the
     *  lookup, which {@code maps} is, a stop is one as well, and so is a claim
     *  list, whose restores are stops.
     *
     *  <p>An effect whose sources all repeat needs less in a core without the
     *  lookup. The model does not follow such a source through a row that
     *  writes the timer. Only the rows up to the first start that resets both
     *  then count, because the model has the timer as stopped until then. */
    static boolean changes(TuneFile tune, int i, boolean maps) {
        if (maps && (tune.claims().effects() & 1 << i) != 0) {
            return true;
        }
        int t = Columns.EFFECT + 4 * i;
        byte[] sources = tune.table().column(t + 1);
        byte[] controls = tune.table().column(t + 2);
        byte[] counts = tune.table().column(t + 3);
        boolean repeats = !maps && started(tune, i).stream()
                .map(s -> tune.sources().get(s - 1))
                .allMatch(source -> source.repeat() < source.rows());
        for (int r = 0; r < sources.length; r++) {
            int source = sources[r] & 0xFF;
            int control = controls[r] & 0xFF;
            if (source > 0x80) {
                if (control < (0x80 | Columns.TIMER_RESET | Columns.PLACE_RESET)) {
                    return true;
                }
                if (repeats) {
                    return false;
                }
            } else if ((control & 0x80) != 0 || counts[r] != 0 || source == 0x80 && maps) {
                return true; // the model only notes a stop without these
            }
        }
        return false;
    }

    /** Whether source {@code s} has one column with a marker and plays once.
     *  With the ring the player starts it on the counted handler also under
     *  cut 0 (68k/player/effect.S, {@code _xnow}). */
    private static boolean endsAlone(TuneFile tune, int s) {
        if (s < 1 || s > tune.sources().size() || tune.counted().get(s - 1)) {
            return false;
        }
        Table source = tune.sources().get(s - 1);
        return source.columns() == 1 && source.repeat() == source.rows();
    }

    /** Whether a row sets column {@code c} and has all of these bits in it.
     *  For the mapping column this is whether an effect needs its code for a
     *  remap, and for the control column whether it needs that for a deferred
     *  start. */
    private static boolean sets(TuneFile tune, int c, int bits) {
        if (c >= tune.table().columns()) {
            return false;
        }
        for (byte b : tune.table().column(c)) {
            if ((b & 0x80) != 0 && (b & bits) == bits) {
                return true;
            }
        }
        return false;
    }

    /** Whether a row of the tune has a deferred start of effect {@code i}. */
    private static boolean defers(TuneFile tune, int i) {
        return (tune.effects() & Columns.DEFERS) != 0
                && sets(tune, Columns.EFFECT + 4 * i + 2, Columns.DEFERRED);
    }

    /**
     * The lookup handlers that a tune uses, as blocks such as {@code lt1}. An
     * effect needs one when it starts a source with a transformation, and
     * when a remap changes a running source to a transformation. The kind
     * follows from the source and from the target on which it was started. A
     * square and a source of one row use their normal handler, which has the
     * result in its values.
     *
     * <p>The rows are followed as the player reads them. The loop is repeated
     * until each effect is in a state in which it was before. After a
     * deferred start on a running timer there are two sources that a remap
     * can reach, the old and the new one.
     *
     * <p>A short loop on one of the effects in {@code loops} has the result in
     * the values of its handlers too.
     */
    static Set<String> lookups(TuneFile tune, int loops) {
        Set<String> out = new LinkedHashSet<>();
        if (!Columns.maps(tune.effects())) {
            return out;
        }
        Table table = tune.table();
        byte[][] columns = Columns.of(table);
        int[] target = new int[4];
        int[] mapping = new int[4];
        List<Set<Integer>> running = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            running.add(new java.util.TreeSet<>());
        }
        for (int row = 0; row < table.rows(); row++) {
            lookupRow(tune, columns, row, target, mapping, running, loops, out);
        }
        Set<List<Integer>> seen = new java.util.HashSet<>();
        while (table.repeat() < table.rows()) {
            List<Integer> state = new ArrayList<>();
            for (int i = 0; i < 4; i++) {
                state.add(target[i]);
                state.add(mapping[i]);
                state.add(-1);
                state.addAll(running.get(i));
            }
            if (!seen.add(state)) {
                break;
            }
            for (int row = table.repeat(); row < table.rows(); row++) {
                lookupRow(tune, columns, row, target, mapping, running, loops, out);
            }
        }
        return out;
    }

    /** Handles the effect columns of one row for {@link #lookups}. A running
     *  source is kept with its target in one number, 64 times the source plus
     *  the target. */
    private static void lookupRow(TuneFile tune, byte[][] columns, int row, int[] target,
                                  int[] mapping, List<Set<Integer>> running,
                                  int loops, Set<String> out) {
        for (int i = 0; i < 4; i++) {
            if ((tune.effects() & 1 << i) == 0) {
                continue;
            }
            int t = Columns.EFFECT + 4 * i;
            int tg = columns[t][row] & 0xFF;
            int src = columns[t + 1][row] & 0xFF;
            int control = columns[t + 2][row] & 0xFF;
            int map = columns[tune.mapping(i)][row] & 0xFF;
            if ((tg & 0x80) != 0) {
                target[i] = tg & 0x7F;
            }
            if ((src & 0x80) != 0) {
                int s = src & 0x7F;
                if (s == 0) {
                    running.get(i).clear();
                    continue;
                }
                if ((map & 0x80) != 0) {
                    mapping[i] = map & 0x7F;
                }
                if (mapping[i] != 0) {
                    mapped(tune, s, target[i], i, loops, out);
                }
                boolean deferred = (control & 0x80) != 0 && (control & Columns.DEFERRED) != 0;
                if (!deferred || running.get(i).isEmpty()) {
                    running.get(i).clear();
                }
                running.get(i).add(s * 64 + target[i]);
            } else if ((map & 0x80) != 0) {
                mapping[i] = map & 0x7F;
                if (mapping[i] != 0) {
                    for (int one : running.get(i)) {
                        mapped(tune, one / 64, one % 64, i, loops, out);
                    }
                }
            }
        }
    }

    /** Adds the lookup handler on effect {@code i} for source {@code s} with
     *  a transformation on this target. */
    private static void mapped(TuneFile tune, int s, int target, int i, int loops,
                               Set<String> out) {
        if ((loops & 1 << i) != 0 && Loops.in(tune, s)) {
            return;
        }
        String kind = lookup(tune, s, target);
        if (kind != null) {
            out.add(kind + i);
        }
    }

    /**
     * The counted handlers that a tune with cuts uses, as blocks such as
     * {@code counted} and {@code counted0}, or {@code lc} and {@code lc1}
     * with a transformation. The rows are followed as for the lookup
     * handlers, with these rules (68k/player/cut.S, ymxr_recut):
     *
     * <ul>
     * <li>A start with cut 1 to 127 runs on the counted handler. The cut can
     *     be one that an earlier row set.
     * <li>A row that changes the cut of a running source, a recut, also moves
     *     it to the counted handler. The exception is a square or a source of
     *     one row if the new cut is its whole table. It then keeps its
     *     handler, unless a start is still pending.
     * <li>After a recut to cut 0 the source stays on the counted handler. In
     *     a core without the ring that needs {@code several}, which has the
     *     routine ymxr_widereset for this.
     * <li>A remap changes between the counted handler without and with a
     *     transformation.
     * <li>A row with a recut and a remap makes the recut first, so it uses
     *     the counted handlers of both mappings.
     * <li>With the ring, a source of one column that plays once also starts
     *     on the counted handler, if no mapping runs. This is so on the
     *     effects in {@code cutting}, which are those that any tune of the set
     *     cuts. For a core without the ring {@code cutting} is 0.
     * <li>A deferred start on a running timer has the cut and the mapping of
     *     its row, and can happen at any later row. Until then both sources
     *     are followed.
     * <li>A Stop ends the source of the effect.
     * </ul>
     */
    static Set<String> counted(TuneFile tune, int cutting) {
        Set<String> out = new LinkedHashSet<>();
        if (!Columns.cuts(tune.effects())) {
            return out;
        }
        Table table = tune.table();
        byte[][] columns = Columns.of(table);
        Under[] under = {new Under(), new Under(), new Under(), new Under()};
        for (int row = 0; row < table.rows(); row++) {
            countedRow(tune, columns, row, cutting, under, out);
        }
        Set<String> seen = new java.util.HashSet<>();
        while (table.repeat() < table.rows()) {
            if (!seen.add(Arrays.toString(under))) {
                break;
            }
            for (int row = table.repeat(); row < table.rows(); row++) {
                countedRow(tune, columns, row, cutting, under, out);
            }
        }
        return out;
    }

    /** A source that an effect runs, or will run when a pending start
     *  happens: its target, whether it has a cut 1 to 127, its mapping, and
     *  whether it is on the counted handler. */
    private record Runs(int source, int target, boolean cut, int mapping, boolean counting,
                        boolean pending) {
    }

    /** The state of an effect for {@link #counted}: the last target, cut and
     *  mapping that rows set, and its sources. */
    private static final class Under {
        int target;
        int cut;
        int mapping;
        Set<Runs> runs = new LinkedHashSet<>();

        @Override
        public String toString() {
            List<String> each = new ArrayList<>();
            for (Runs one : runs) {
                each.add(one.toString());
            }
            java.util.Collections.sort(each);
            return target + " " + cut + " " + mapping + " " + each;
        }
    }

    /** Handles the effect columns of one row for {@link #counted}. */
    private static void countedRow(TuneFile tune, byte[][] columns, int row, int cutting,
                                   Under[] under, Set<String> out) {
        for (int i = 0; i < 4; i++) {
            if ((tune.effects() & 1 << i) == 0) {
                continue;
            }
            Under one = under[i];
            int t = Columns.EFFECT + 4 * i;
            int tg = columns[t][row] & 0xFF;
            int src = columns[t + 1][row] & 0xFF;
            int control = columns[t + 2][row] & 0xFF;
            int map = Columns.maps(tune.effects()) ? columns[tune.mapping(i)][row] & 0xFF : 0;
            int cut = columns[tune.cut(i)][row] & 0xFF;
            if ((tg & 0x80) != 0) {
                one.target = tg & 0x7F;
            }
            if ((src & 0x80) != 0) {
                int s = src & 0x7F;
                if (s == 0) {
                    one.runs.clear();
                    continue;
                }
                if ((map & 0x80) != 0) {
                    one.mapping = map & 0x7F;
                }
                if ((cut & 0x80) != 0) {
                    one.cut = cut & 0x7F;
                }
                boolean deferred = (control & 0x80) != 0 && (control & Columns.DEFERRED) != 0;
                boolean pending = deferred && !one.runs.isEmpty();
                if (!pending) {
                    one.runs.clear();
                }
                boolean counting = one.cut != 0
                        || (cutting & 1 << i) != 0 && one.mapping == 0 && endsAlone(tune, s);
                one.runs.add(new Runs(s, one.target, one.cut != 0, one.mapping, counting,
                        pending));
            } else {
                if ((cut & 0x80) != 0) {
                    one.cut = cut & 0x7F;
                    boolean pending = one.runs.stream().anyMatch(Runs::pending);
                    Set<Runs> next = new LinkedHashSet<>();
                    for (Runs r : one.runs) {
                        if (r.pending()) {
                            next.add(r);
                        }
                        boolean keeps = !r.counting() && !pending && whole(tune, r.source(), one.cut);
                        next.add(new Runs(r.source(), r.target(), one.cut != 0, r.mapping(),
                                keeps ? r.counting() : r.counting() || r.cut() || one.cut != 0,
                                false));
                    }
                    one.runs = next;
                    // the remap of this row comes after the recut
                    // (68k/player/effect.S, _remapck)
                    handlers(tune, i, cutting, one, out);
                }
                if ((map & 0x80) != 0) {
                    one.mapping = map & 0x7F;
                    Set<Runs> next = new LinkedHashSet<>();
                    for (Runs r : one.runs) {
                        if (r.pending()) {
                            next.add(r);
                        }
                        next.add(new Runs(r.source(), r.target(), r.cut(), one.mapping,
                                r.counting(), false));
                    }
                    one.runs = next;
                }
            }
            handlers(tune, i, cutting, one, out);
        }
    }

    /** Adds the counted handlers of the sources of effect {@code i}, for
     *  {@link #counted}. A reset of the place without a cut calls
     *  ymxr_widereset. That is in {@code several}, and in a core with the ring
     *  it is outside the blocks (68k/player/buffer.S). With the ring
     *  {@code cutting} is not 0. */
    private static void handlers(TuneFile tune, int i, int cutting, Under one,
            Set<String> out) {
        for (Runs r : one.runs) {
            if (Pitch.is(r.target())) {
                continue;
            }
            String kind = null;
            if (tune.copies() && r.source() == tune.count()) {
                kind = r.mapping() == 0 ? copyKind(r.target()) : copyLookup(r.target());
            } else if (r.source() >= 1 && r.source() <= tune.sources().size()) {
                Table source = tune.sources().get(r.source() - 1);
                kind = r.mapping() == 0 ? kind(source, true)
                        : countedLookup(source.columns(), r.target());
            }
            if (r.counting() && kind != null) {
                out.add(kind);
                out.add(kind + i);
                if (!r.cut() && cutting == 0) {
                    out.add("several");
                }
            }
        }
    }

    /** Whether cut {@code n} is the whole table of source {@code s}, in the
     *  cases where a recut then keeps the handler (68k/player/cut.S,
     *  ymxr_recut). These are the sources with the handler for one row, with
     *  any cut, and squares, with cut 0 or with a cut of rows 0 and 1. All
     *  other sources change to the counted handler. */
    private static boolean whole(TuneFile tune, int s, int n) {
        if (s < 1 || s > tune.sources().size()) {
            return false;
        }
        switch (kind(tune.sources().get(s - 1), tune.counted().get(s - 1))) {
            case "one" -> {
                return true;
            }
            case "square" -> {
                if (n == 0) {
                    return true;
                }
                if (n > tune.cuts().size()) {
                    return false;
                }
                TuneFile.Cut cut = tune.cuts().get(n - 1);
                return cut.first() == 0 && cut.last() == 1;
            }
            default -> {
                return false;
            }
        }
    }

    /** The counted lookup kind for a source with this many columns on this
     *  target (68k/player/cut.S, ymxr_kstart). */
    private static String countedLookup(int columns, int target) {
        return switch (columns) {
            case 1 -> "lc";
            case 2 -> target >= NOISE ? "lf" : "le";
            default -> target == BUZZER ? "lg" : "lh";
        };
    }

    /** The lookup kind for source {@code s} on this target, or null for a
     *  square or a source of one row (68k/player/lookup_start.S, .kind), and
     *  for a pitch target, which does not use the mapping (SPEC.md 1.10.1). */
    static @org.jspecify.annotations.Nullable String lookup(TuneFile tune, int s, int target) {
        if (tune.copies() && s == tune.count()) {
            return copyLookup(target);
        }
        if (s < 1 || s > tune.sources().size() || Pitch.is(target)) {
            return null;
        }
        Table source = tune.sources().get(s - 1);
        switch (kind(source, tune.counted().get(s - 1))) {
            case "square", "one":
                return null;
            case "general":
                return "lk";
            case "counted":
                return "lc";
            case "two":
                return target >= NOISE ? "ln" : "lt";
            case "three":
                return target == BUZZER ? "lb" : "lv";
            case "countedthree":
                return target == BUZZER ? "lg" : "lh";
            default:
                return target >= NOISE ? "lf" : "le";
        }
    }

    /** Two targets for which the transformation is not for the usual column:
     *  from setNoiseA on it is for the first value, and for setBuzzer, with
     *  three columns, it is for the last (SPEC.md 1.10.1). */
    private static final int NOISE = 22;
    private static final int BUZZER = 21;

    /** The sources that effect {@code i} starts: the numbers in its source
     *  column with bit 7 set, from 1 up to the number of sources (SPEC.md
     *  1.8.3). */
    static Set<Integer> started(TuneFile tune, int i) {
        byte[] column = tune.table().column(Columns.EFFECT + 4 * i + 1);
        Set<Integer> out = new java.util.TreeSet<>();
        for (byte b : column) {
            int s = b & 0x7F;
            if ((b & 0x80) != 0 && s > 0 && s <= tune.sources().size()) {
                out.add(s);
            }
        }
        return out;
    }

    /** The kind of tick handler for a source, which is also the name of its
     *  block, or {@code general}. Init of the player chooses in the same way
     *  (68k/player/init.S). */
    static String kind(Table source, boolean counted) {
        if (counted) {
            return switch (source.columns()) {
                case 1 -> "counted";
                case 2 -> "envelope";
                default -> "countedthree";
            };
        }
        if (source.columns() == 2) {
            return "two";
        }
        if (source.columns() == 3) {
            return "three";
        }
        if (source.repeat() == 0 && source.rows() == 2) {
            return "square";
        }
        if (source.repeat() == 0 && source.rows() == 1) {
            return "one";
        }
        return "general";
    }

    /**
     * The core with only these blocks (doc/LINKER.md, The link). It leaves
     * out the pieces of the others, sets the size of each gap, corrects each
     * field, and writes the masks and the zeros for the blocks. With the block
     * {@code loop} it also leaves out {@link #SQUARE_STARTS}.
     *
     * <p>The workspace keeps the room of the complete core.
     *
     * @throws IllegalArgumentException if a value does not fit its field
     */
    static byte[] link(byte[] core, Pieces table, Set<String> blocks) {
        return link(core, table, blocks, List.of());
    }

    /**
     * The same, with a workspace that only has room for {@code tunes}: for as
     * many sources as the tune with the most has, and in a buffered core for
     * two slots of the largest size that a tune needs. Without tunes the
     * workspace keeps the room of the complete core.
     *
     * @throws IllegalArgumentException if a value does not fit its field
     */
    static byte[] link(byte[] core, Pieces table, Set<String> blocks, List<TuneFile> tunes) {
        // the bytes that are removed from each piece: all of them for a piece
        // that is left out, and a part of a gap that gets smaller
        Map<String, Integer> lost = new java.util.HashMap<>();
        boolean loops = blocks.contains("loop") && loops(table);
        for (Pieces.Piece piece : table.pieces()) {
            if (!blocks.contains(piece.block())
                    || loops && SQUARE_STARTS.contains(piece.name())) {
                lost.put(piece.name(), piece.size());
            }
        }
        Map<String, Pieces.Piece> byName = new java.util.HashMap<>();
        for (Pieces.Piece piece : table.pieces()) {
            byName.put(piece.name(), piece);
        }
        // The gaps are calculated twice, with the references of the complete
        // core and with newly chosen ones. The link uses the smaller result,
        // or the first if they are equal.
        Map<Integer, Integer> carried = new java.util.LinkedHashMap<>();
        for (Pieces.Align align : table.aligns()) {
            if (align.word() >= 0) {
                carried.put(align.word(), Pieces.value(core, align.word(), 2));
            }
        }
        Map<String, Integer> asCarried = new java.util.HashMap<>(lost);
        gaps(table, byName, asCarried, carried, false);
        Map<Integer, Integer> references = new java.util.LinkedHashMap<>();
        Map<String, Integer> picked = new java.util.HashMap<>(lost);
        gaps(table, byName, picked, references, true);
        for (Pieces.Align align : table.aligns()) {
            if (align.word() >= 0 && !references.containsKey(align.word())) {
                references.put(align.word(), free(references,
                        carried.getOrDefault(align.word(), 0)));
            }
        }
        if (sum(picked) <= sum(asCarried)) {
            references = carried;
            lost.putAll(asCarried);
        } else {
            lost.putAll(picked);
        }
        for (Pieces.Twin twin : table.twins()) {
            int copy = lost.getOrDefault(twin.copy(), 0);
            int first = lost.getOrDefault(twin.first(), 0);
            if (copy != first) {
                throw new IllegalArgumentException("piece " + twin.copy() + " loses " + copy
                        + " bytes and " + twin.first() + ", which it copies, " + first);
            }
        }
        byte[] moved = Arrays.copyOf(core, core.length);
        for (Pieces.Field field : table.fields()) {
            int by = 0;
            for (Map.Entry<String, Integer> move : field.moves().entrySet()) {
                by += move.getValue() * lost.getOrDefault(move.getKey(), 0);
            }
            if (by == 0) {
                continue;
            }
            // the field at 26 is an offset from the start of the core, and
            // all other fields of a word are displacements
            int value = (field.at() == Sndh.CORE_HANDLERS_AT
                    ? Tune.getWord(core, field.at())
                    : Pieces.value(core, field.at(), field.width())) - by;
            if (field.width() == 1) {
                // a short branch with displacement 0 does not exist, since on
                // a 68000 it is a branch with a word
                if (value < Byte.MIN_VALUE || value > Byte.MAX_VALUE || value == 0) {
                    throw new IllegalArgumentException("the byte field at " + field.at()
                            + " is " + value + " linked");
                }
                moved[field.at()] = (byte) value;
            } else {
                int least = field.at() == Sndh.CORE_HANDLERS_AT ? 0 : Short.MIN_VALUE;
                int most = field.at() == Sndh.CORE_HANDLERS_AT ? 0xFFFF : Short.MAX_VALUE;
                if (value < least || value > most) {
                    throw new IllegalArgumentException("the word field at " + field.at()
                            + " is " + value + " linked");
                }
                Tune.putWord(moved, field.at(), value);
            }
        }
        for (Pieces.Mask mask : table.masks()) {
            int bits = 0;
            for (int i = 0; i < 16; i++) {
                if (blocks.contains(mask.prefix() + i)) {
                    bits |= 1 << i;
                }
            }
            Tune.putWord(moved, mask.at(), bits);
        }
        for (Pieces.Zero zero : table.zeros()) {
            for (int i = 0; i < 4; i++) {
                if (!blocks.contains(zero.prefix() + i)) {
                    Tune.putWord(moved, zero.at() + 2 * i, 0);
                }
            }
        }
        if (!tunes.isEmpty()) {
            int sources = tunes.stream().mapToInt(TuneFile::count).max().orElseThrow();
            reduce(moved, table.sources(), Pieces.MOST_SOURCES - sources);
        }
        if (!tunes.isEmpty() && !table.slots().isEmpty()) {
            int flags = Tune.getWord(core, Sndh.CORE_FLAGS_AT);
            int slot = tunes.stream().mapToInt(tune -> Sndh.slot(flags, tune)).max()
                    .orElseThrow();
            reduce(moved, table.slots(), Tune.getWord(core, Sndh.frameAt(flags)) - slot);
        }
        for (Map.Entry<Integer, Integer> reference : references.entrySet()) {
            Tune.putWord(moved, reference.getKey(), reference.getValue());
        }
        java.io.ByteArrayOutputStream linked = new java.io.ByteArrayOutputStream();
        int from = 0;
        for (Pieces.Piece piece : table.pieces()) {
            int loses = lost.getOrDefault(piece.name(), 0);
            if (loses == 0) {
                continue;
            }
            linked.write(moved, from, piece.from() - from);
            // a gap with another size is filled with zeros, as the assembler
            // does
            linked.write(new byte[piece.size() - loses], 0, piece.size() - loses);
            from = piece.to();
        }
        linked.write(moved, from, core.length - from);
        return linked.toByteArray();
    }

    /** Corrects the words that depend on the size of the workspace, for
     *  {@code less} sources less, or for slots that are so many bytes
     *  smaller. */
    private static void reduce(byte[] core, List<Pieces.Room> words, int less) {
        for (Pieces.Room word : words) {
            Tune.putWord(core, word.at(), Tune.getWord(core, word.at()) - word.by() * less);
        }
    }

    /** Whether the core with this table has the code for the short loops. A
     *  core with deferred starts or with the ring does not have it. */
    static boolean loops(Pieces table) {
        return table.pieces().stream().anyMatch(piece -> piece.block().equals("loop"));
    }

    /**
     * Calculates how many bytes are removed from each gap that the link
     * keeps, and adds this to {@code lost}. A gap gets the size with which
     * the byte after it has the required offset modulo 256. For a lookup
     * handler that offset is the reference of its effect. With {@code pick},
     * the first gap of an effect chooses the reference, so that this gap is
     * empty. If another effect already has that reference, it is the next
     * free one, in steps of 2 bytes.
     */
    private static void gaps(Pieces table, Map<String, Pieces.Piece> byName,
                             Map<String, Integer> lost, Map<Integer, Integer> references,
                             boolean pick) {
        for (Pieces.Align align : table.aligns()) {
            Pieces.Piece gap = byName.get(align.gap());
            if (gap == null || lost.containsKey(gap.name())) {
                continue;
            }
            int from = linked(table, lost, gap.from());
            int anchor = linked(table, lost, align.anchor());
            int add = align.add();
            if (align.word() >= 0) {
                if (pick && !references.containsKey(align.word())) {
                    int least = Math.floorMod(from + align.base() - anchor, 256);
                    references.put(align.word(), free(references, least));
                }
                add = references.getOrDefault(align.word(), align.add());
            }
            int length = Math.floorMod(anchor + add - from - align.base(), 256);
            lost.put(gap.name(), gap.size() - length);
        }
    }

    private static int sum(Map<String, Integer> lost) {
        int sum = 0;
        for (int one : lost.values()) {
            sum += one;
        }
        return sum;
    }

    /** The first reference from {@code at} on, in steps of 2 bytes and modulo
     *  256, that is not in use. */
    private static int free(Map<Integer, Integer> references, int at) {
        int offset = at;
        while (references.containsValue(offset)) {
            offset = (offset + 2) & 255;
        }
        return offset;
    }

    /** The offset in the linked core of the byte at {@code at}: less all
     *  bytes that were removed before it. */
    private static int linked(Pieces table, Map<String, Integer> lost, int at) {
        int by = 0;
        for (Pieces.Piece piece : table.pieces()) {
            if (piece.to() <= at) {
                by += lost.getOrDefault(piece.name(), 0);
            }
        }
        return at - by;
    }

    /** The blocks of the table that are not in {@code blocks}, in the order
     *  of {@link #BLOCKS}. */
    static List<String> leftOut(Pieces table, Set<String> blocks) {
        Set<String> all = new LinkedHashSet<>();
        for (Pieces.Piece piece : table.pieces()) {
            all.add(piece.block());
        }
        List<String> out = new ArrayList<>();
        for (String block : BLOCKS) {
            if (all.contains(block) && !blocks.contains(block)) {
                out.add(block);
            }
        }
        return out;
    }
}
