package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.ymxs.Chip;
import org.ymxs.YMXS.Cut;
import org.ymxr.Version12.Effect;
import org.ymxr.Version12.Identity;
import org.ymxr.Version12.Pair;
import org.ymxs.YMXS.Register;
import org.ymxr.Version12.Retune;
import org.ymxr.Version12.Row;
import org.ymxr.Version12.Single;
import org.ymxs.YMXS.Timer;
import org.ymxr.Version12.Timing;
import org.ymxr.Version12.Transformation;
import org.ymxr.Version12.Two;
import org.ymxs.YMXS.Voice;

/**
 * Tunes that sync a voice, written as version 13 and read back. Bit 5 of each
 * coarse column marks a voice that the row syncs, and a player reads it in
 * every row (SPEC.md 1.12, 3.3.5). The tests cover the record (7.3), the
 * errors in such a file (3.3.4), and the bound tune, which has the layout of
 * version 9, 10 or 11 with bit 7 of byte 10 set (BINARIES.md 1.2).
 */
class SyncTest {

    /** Syncs in a frame beside two effects, for the conformance kit.
     *
     *  <ul>
     *  <li>Voice A does not have an effect, and is synced in rows 0, 5, 9 and
     *      13.
     *  <li>Voice B has copy from frame on setToneB, with Timer A, from row 1
     *      to row 9. The frame leaves the syncs in rows 3 and 8 to it, and
     *      does the one in row 12.
     *  <li>Voice C has a source of four rows on setToneC, with Timer B, from
     *      row 2. In row 5, a deferred start of a drum on setR8 waits for the
     *      last row of that source, with about one tick in a frame. The frame
     *      leaves the syncs in rows 5 and 6 to the source. It does those in
     *      rows 7 and 11, after the drum has replaced that source, and in row
     *      14, after the stop in row 13.
     *  </ul> */
    static Version12.Tune tune() {
        Pair tone = new Pair("tone C", Version12.repeating(List.of(new Two(50, 2),
                new Two(55, 2), new Two(60, 2), new Two(65, 2)), 0));
        Single drum = new Single("drum", Version12.once(List.of(15, 12, 9, 6)));
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 16; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(1).put(Timer.A, Version12.copying(Version12.target(15), Chip.prescaler(4), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(10).put(Timer.A, Version12.STOP);
        effects.get(2).put(Timer.B, Version12.starting(Version12.target(16), tone,
                Chip.prescaler(200), 255, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(5).put(Timer.B, Version12.starting(Version12.target(8), drum,
                Chip.prescaler(200), 255, false, true, true, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(13).put(Timer.B, Version12.STOP);
        Map<Register, Integer> first = new EnumMap<>(Register.class);
        first.putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        first.putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        List<Map<Register, Integer>> registers = new ArrayList<>();
        for (int r = 0; r < 16; r++) {
            registers.add(Map.of());
        }
        registers.set(0, first);
        registers.set(3, Map.of(Register.R2, 90));
        registers.set(5, Map.of(Register.R0, 150));
        registers.set(9, Map.of(Register.R0, 120));
        registers.set(10, Map.of(Register.R2, 80));
        List<Set<Voice>> syncs = new ArrayList<>();
        for (int r = 0; r < 16; r++) {
            Set<Voice> one = EnumSet.noneOf(Voice.class);
            if (r == 0 || r == 5 || r == 9 || r == 13) {
                one.add(Voice.A);
            }
            if (r == 0 || r == 3 || r == 8 || r == 12) {
                one.add(Voice.B);
            }
            if (r == 0 || r == 5 || r == 6 || r == 7 || r == 11 || r == 14) {
                one.add(Voice.C);
            }
            syncs.add(one);
        }
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < 16; r++) {
            rows.add(new Row(registers.get(r), effects.get(r), syncs.get(r), Map.of()));
        }
        return new Version12.Tune("Syncs at frames", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** The targets of a sync, for the conformance kit. This is the tune in
     *  {@code sync.json} of the YMXS kit, but Timer C uses the identity, and
     *  Timers A and C have a prescaler of 10 instead of 4. Row 0 syncs the
     *  three voices. On syncToneA there is copy from frame with Timer A from
     *  row 1, on syncToneB a source of two rows with Timer B from row 3, and
     *  on syncToneC copy from frame with Timer C from row 4. Rows 2, 5, 6 and
     *  7 sync a voice in their frame, and in row 5 this is the voice on which
     *  Timer A runs. Timers A and B stop in row 6, and C in row 7. */
    static Version12.Tune targets() {
        Pair pulse = new Pair("pulse", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0)), 0));
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(1).put(Timer.A, Version12.copying(Version12.target(25), Chip.prescaler(10), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(3).put(Timer.B, Version12.starting(Version12.target(26), pulse,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(0, 1)));
        effects.get(4).put(Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(6).put(Timer.A, Version12.STOP);
        effects.get(6).put(Timer.B, Version12.STOP);
        effects.get(7).put(Timer.C, Version12.STOP);
        Map<Register, Integer> first = new EnumMap<>(Register.class);
        first.putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        first.putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        List<Map<Register, Integer>> registers = List.of(first, Map.of(),
                Map.of(Register.R0, 180), Map.of(), Map.of(), Map.of(), Map.of(),
                Map.of(Register.R4, 60));
        List<Set<Voice>> syncs = List.of(Set.of(Voice.A, Voice.B, Voice.C), Set.of(),
                Set.of(Voice.B), Set.of(), Set.of(), Set.of(Voice.A), Set.of(Voice.A),
                Set.of(Voice.C));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            rows.add(new Row(registers.get(r), effects.get(r), syncs.get(r), Map.of()));
        }
        return new Version12.Tune("Sync squares", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** A target of a sync together with volumes that have a mapping, for the
     *  conformance kit:
     *
     *  <ul>
     *  <li>Timer A: a square of two rows on syncToneA with the identity, from
     *      row 1 to row 9.
     *  <li>Timer B: a sample of ten rows on setR8, the volume of voice A,
     *      with "half volume", from row 2 to row 10.
     *  <li>Timer D: the same sample on setR10 with "inverted", as a deferred
     *      start in row 3, to row 11.
     *  </ul>
     *
     *  <p>Rows 0 and 8 sync voice A in their frame, row 8 while Timer A runs
     *  on it, and row 6 sets R0 while Timer A runs. */
    static Version12.Tune volume() {
        Pair pulse = new Pair("pulse", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0)), 0));
        Single sample = Version12.repeating("sample", List.of(15, 13, 10, 6, 2, 0, 3, 8, 12, 14),
                0);
        Transformation half = new Transformation("half volume", List.of(0, 0, 1, 1, 2, 2, 3,
                3, 4, 4, 5, 5, 6, 6, 7, 7));
        Transformation inverted = new Transformation("inverted", List.of(15, 14, 13, 12, 11,
                10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0));
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < 12; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(1).put(Timer.A, Version12.starting(Version12.target(25), pulse, Chip.prescaler(4),
                100, true, true, false, Version12.NO_PARTS, new Cut(0, 1)));
        effects.get(2).put(Timer.B, Version12.starting(Version12.target(8), sample,
                Chip.prescaler(10), 80, true, true, false, Version12.mapping(half), new Cut(0, 9)));
        effects.get(3).put(Timer.D, Version12.starting(Version12.target(10), sample,
                Chip.prescaler(16), 100, true, true, true, Version12.mapping(inverted),
                new Cut(0, 9)));
        effects.get(9).put(Timer.A, Version12.STOP);
        effects.get(10).put(Timer.B, Version12.STOP);
        effects.get(11).put(Timer.D, Version12.STOP);
        Map<Register, Integer> first = new EnumMap<>(Register.class);
        first.putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        first.putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < 12; r++) {
            Map<Register, Integer> registers = r == 0 ? first
                    : r == 6 ? Map.of(Register.R0, 180) : Map.of();
            Set<Voice> syncs = r == 0 || r == 8 ? Set.of(Voice.A) : Set.of();
            rows.add(new Row(registers, effects.get(r), syncs, Map.of()));
        }
        return new Version12.Tune("Sync square under a mapped volume", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** A row of the structure: its registers, its effects, the voices that it
     *  syncs, and the sync length of each voice, which is 1 if
     *  {@code lengths} does not have it (YMXS, SPEC.md 1.6). */
    static Row row(Map<Register, Integer> registers, Map<Timer, Effect> effects,
                   Set<Voice> syncs, Map<Voice, Integer> lengths) {
        return new Row(registers, effects, syncs, lengths);
    }

    /** Sync lengths, for the conformance kit. The rows sync each voice in
     *  their frame with the lengths 1 to 16, to periods with a fine byte of 0
     *  and with others, and rows 6 and 7 come after a fine byte of 0. A
     *  square of four rows runs on syncToneA with Timer A from row 8 to row
     *  11. Two of its rows have a fine byte of 0, and rows 8 to 10 set
     *  lengths above 1 for its ticks. Row 14 sets the sync length of voice C
     *  without a sync. */
    static Version12.Tune lengths() {
        Pair square = new Pair("fine zero", Version12.repeating(List.of(new Two(0, 1),
                new Two(150, 0), new Two(0, 2), new Two(90, 0)), 0));
        int count = 16;
        List<Map<Register, Integer>> registers = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            registers.add(new EnumMap<>(Register.class));
        }
        registers.get(0).putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        registers.get(0).putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        registers.get(3).putAll(Map.of(Register.R2, 0, Register.R3, 1));
        registers.get(6).putAll(Map.of(Register.R0, 0, Register.R1, 1));
        registers.get(9).putAll(Map.of(Register.R2, 120, Register.R3, 0));
        registers.get(12).putAll(Map.of(Register.R4, 0, Register.R5, 2));
        Map<Integer, Set<Voice>> syncs = Map.of(0, Set.of(Voice.A), 1, Set.of(Voice.B),
                2, Set.of(Voice.A), 3, Set.of(Voice.B), 4, Set.of(Voice.B), 5, Set.of(Voice.C),
                6, Set.of(Voice.A), 7, Set.of(Voice.A), 9, Set.of(Voice.B),
                10, Set.of(Voice.B));
        Map<Integer, Set<Voice>> more = Map.of(12, Set.of(Voice.C), 13, Set.of(Voice.C));
        Map<Integer, Map<Voice, Integer>> lengths = Map.ofEntries(
                Map.entry(2, Map.of(Voice.A, 2)), Map.entry(3, Map.of(Voice.B, 3)),
                Map.entry(4, Map.of(Voice.B, 16)), Map.entry(5, Map.of(Voice.C, 11)),
                Map.entry(7, Map.of(Voice.A, 8)), Map.entry(8, Map.of(Voice.A, 2)),
                Map.entry(9, Map.of(Voice.A, 3)), Map.entry(10, Map.of(Voice.A, 16, Voice.B, 8)),
                Map.entry(13, Map.of(Voice.C, 2)), Map.entry(14, Map.of(Voice.C, 3)));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            Map<Timer, Effect> effects = new EnumMap<>(Timer.class);
            if (r == 8) {
                effects.put(Timer.A, Version12.starting(Version12.target(25), square,
                        Chip.prescaler(50), 100, true, true, false, Version12.NO_PARTS,
                        new Cut(0, 3)));
            } else if (r == 11) {
                effects.put(Timer.A, Version12.STOP);
            }
            Set<Voice> synced = new java.util.HashSet<>(syncs.getOrDefault(r, Set.of()));
            synced.addAll(more.getOrDefault(r, Set.of()));
            rows.add(row(registers.get(r), effects, synced, lengths.getOrDefault(r, Map.of())));
        }
        return new Version12.Tune("Sync lengths", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** The ticks of the targets of a sync, for the conformance kit, with the
     *  sync lengths 1 to 16 that the rows set. Copy from frame runs on
     *  syncToneA with Timer A from row 1 to row 14, and on syncToneC with
     *  Timer C from row 3 to row 14. A source of four rows runs on syncToneB
     *  with Timer B from row 2 to row 13. Row 8 sets the fine frame value of
     *  voice A to 0, and row 9 sets it back. Rows 10 and 11 do the same for
     *  voice C. */
    static Version12.Tune ticks() {
        Pair steps = new Pair("steps", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0), new Two(130, 1), new Two(120, 0)), 0));
        int count = 16;
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        List<Map<Register, Integer>> registers = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            effects.add(new EnumMap<>(Timer.class));
            registers.add(new EnumMap<>(Register.class));
        }
        effects.get(1).put(Timer.A, Version12.copying(Version12.target(25), Chip.prescaler(10), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(2).put(Timer.B, Version12.starting(Version12.target(26), steps,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(3).put(Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(13).put(Timer.B, Version12.STOP);
        effects.get(14).put(Timer.A, Version12.STOP);
        effects.get(14).put(Timer.C, Version12.STOP);
        registers.get(0).putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        registers.get(0).putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        registers.get(6).put(Register.R0, 180);
        registers.get(8).putAll(Map.of(Register.R0, 0, Register.R1, 2));
        registers.get(9).put(Register.R0, 160);
        registers.get(10).putAll(Map.of(Register.R4, 0, Register.R5, 1));
        registers.get(11).put(Register.R4, 70);
        Map<Integer, Map<Voice, Integer>> lengths = Map.ofEntries(
                Map.entry(3, Map.of(Voice.A, 2)), Map.entry(4, Map.of(Voice.A, 3, Voice.B, 2)),
                Map.entry(5, Map.of(Voice.B, 16)), Map.entry(6, Map.of(Voice.C, 2)),
                Map.entry(7, Map.of(Voice.A, 8, Voice.C, 3)), Map.entry(8, Map.of(Voice.A, 2)),
                Map.entry(9, Map.of(Voice.A, 16, Voice.B, 9)), Map.entry(10, Map.of(Voice.C, 8)),
                Map.entry(11, Map.of(Voice.B, 3)), Map.entry(12, Map.of(Voice.A, 3, Voice.C, 2)),
                Map.entry(13, Map.of(Voice.C, 16)));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            Set<Voice> syncs = r == 0 ? Set.of(Voice.A, Voice.B, Voice.C) : Set.of();
            rows.add(row(registers.get(r), effects.get(r), syncs,
                    lengths.getOrDefault(r, Map.of())));
        }
        return new Version12.Tune("Ticks of a sync", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** Copy from frame on the targets of a sync, for the conformance kit:
     *
     *  <ul>
     *  <li>Timer A: copy from frame on syncToneA from row 1. In row 12, a
     *      deferred start of a drum on setR8 replaces it at the next tick. It
     *      stops in row 17.
     *  <li>Timer B: a source of four rows on syncToneB from row 2. Row 6
     *      resets the timer and the place while it runs. It stops in row 16.
     *  <li>Timer C: copy from frame on syncToneC from row 3, then a source on
     *      the same target from row 7, which continues at the current row,
     *      and copy from frame again from row 10. It stops in row 17.
     *  </ul>
     *
     *  <p>Rows set the periods of voices A and C while copy from frame runs
     *  on them, and the sync lengths 1, 8 and 16. */
    static Version12.Tune copies() {
        Pair steps = new Pair("steps", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0), new Two(130, 1), new Two(120, 0)), 0));
        Single drum = new Single("drum", Version12.once(List.of(15, 12, 9, 6)));
        int count = 20;
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        List<Map<Register, Integer>> registers = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            effects.add(new EnumMap<>(Timer.class));
            registers.add(new EnumMap<>(Register.class));
        }
        effects.get(1).put(Timer.A, Version12.copying(Version12.target(25), Chip.prescaler(10), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(2).put(Timer.B, Version12.starting(Version12.target(26), steps,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(3).put(Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(6).put(Timer.B, new Retune(new Timing(Chip.prescaler(10), 80, true, true)));
        effects.get(7).put(Timer.C, Version12.starting(Version12.target(27), steps,
                Chip.prescaler(10), 120, false, false, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(10).put(Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                false, false, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(12).put(Timer.A, Version12.starting(Version12.target(8), drum,
                Chip.prescaler(10), 100, false, true, true, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(16).put(Timer.B, Version12.STOP);
        effects.get(17).put(Timer.A, Version12.STOP);
        effects.get(17).put(Timer.C, Version12.STOP);
        registers.get(0).putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        registers.get(0).putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        registers.get(4).putAll(Map.of(Register.R0, 0, Register.R1, 2));
        registers.get(5).putAll(Map.of(Register.R4, 90, Register.R5, 0));
        registers.get(8).put(Register.R0, 180);
        registers.get(11).putAll(Map.of(Register.R4, 0, Register.R5, 3));
        registers.get(13).put(Register.R4, 60);
        Map<Integer, Map<Voice, Integer>> lengths = Map.ofEntries(
                Map.entry(2, Map.of(Voice.A, 8)), Map.entry(4, Map.of(Voice.A, 16, Voice.C, 8)),
                Map.entry(5, Map.of(Voice.B, 16)), Map.entry(8, Map.of(Voice.A, 1, Voice.C, 16)),
                Map.entry(9, Map.of(Voice.B, 8)), Map.entry(11, Map.of(Voice.C, 1, Voice.A, 8)),
                Map.entry(13, Map.of(Voice.C, 16, Voice.B, 1)));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            Set<Voice> syncs = r == 0 ? Set.of(Voice.A, Voice.B, Voice.C) : Set.of();
            rows.add(row(registers.get(r), effects.get(r), syncs,
                    lengths.getOrDefault(r, Map.of())));
        }
        return new Version12.Tune("Copies of a sync", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** The syncs at a start, for the conformance kit. A start on a target of
     *  a sync with a whole period of its timer syncs the voice at once
     *  (SPEC.md 4.3 step 7).
     *
     *  <ul>
     *  <li>Timer A, syncToneA: a source of four rows starts in row 1 on a
     *      stopped timer. A retune resets the timer in row 4, one in row 6
     *      only writes another prescaler, and one in row 8 resets the timer
     *      and the place. A source of three rows with a reset of the timer
     *      replaces it in row 11. After a stop in row 14, the first source
     *      starts again in row 16 at the kept place.
     *  <li>Timer B, syncToneB: a source of three rows that plays once ends
     *      within the frame of row 2 and starts again in row 5. The source of
     *      four rows replaces it in row 9, and a retune in row 12 resets its
     *      timer and place.
     *  <li>Timer C, syncToneC: the source of three rows starts in row 3, and
     *      a retune in row 7 resets its timer. The source of four rows
     *      replaces it in row 13 with a reset of the timer.
     *  <li>Timer D, which shares its control register with Timer C: a square
     *      on setR8 starts in row 3, and row 10 resets its timer.
     *  </ul>
     *
     *  <p>The rows with starts set the sync lengths 1, 2, 3, 4, 8 and 16. */
    static Version12.Tune starts() {
        Pair steps = new Pair("steps", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0), new Two(130, 1), new Two(120, 0)), 0));
        Pair notes = new Pair("notes", Version12.repeating(List.of(new Two(200, 1),
                new Two(90, 0), new Two(60, 2)), 0));
        Pair once = new Pair("once", Version12.once(List.of(new Two(100, 0), new Two(80, 1),
                new Two(70, 0))));
        Single square = Version12.repeating("square 15", List.of(15, 0), 0);
        int count = 24;
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            effects.add(new EnumMap<>(Timer.class));
        }
        effects.get(1).put(Timer.A, Version12.starting(Version12.target(25), steps,
                Chip.prescaler(10), 100, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(4).put(Timer.A, new Retune(new Timing(Chip.prescaler(10), 90, true, false)));
        effects.get(6).put(Timer.A, new Retune(new Timing(Chip.prescaler(16), 60, false,
                false)));
        effects.get(8).put(Timer.A, new Retune(new Timing(Chip.prescaler(10), 100, true, true)));
        effects.get(11).put(Timer.A, Version12.starting(Version12.target(25), notes,
                Chip.prescaler(10), 110, true, false, false, Version12.NO_PARTS, new Cut(0, 2)));
        effects.get(14).put(Timer.A, Version12.STOP);
        effects.get(16).put(Timer.A, Version12.starting(Version12.target(25), steps,
                Chip.prescaler(10), 100, true, false, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(20).put(Timer.A, Version12.STOP);
        effects.get(2).put(Timer.B, Version12.starting(Version12.target(26), once,
                Chip.prescaler(4), 200, true, true, false, Version12.NO_PARTS, new Cut(0, 2)));
        effects.get(5).put(Timer.B, Version12.starting(Version12.target(26), once,
                Chip.prescaler(4), 200, true, true, false, Version12.NO_PARTS, new Cut(0, 2)));
        effects.get(9).put(Timer.B, Version12.starting(Version12.target(26), steps,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(12).put(Timer.B, new Retune(new Timing(Chip.prescaler(10), 80, true, true)));
        effects.get(18).put(Timer.B, Version12.STOP);
        effects.get(3).put(Timer.C, Version12.starting(Version12.target(27), notes,
                Chip.prescaler(16), 100, true, true, false, Version12.NO_PARTS, new Cut(0, 2)));
        effects.get(7).put(Timer.C, new Retune(new Timing(Chip.prescaler(16), 60, true, false)));
        effects.get(13).put(Timer.C, Version12.starting(Version12.target(27), steps,
                Chip.prescaler(16), 60, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(17).put(Timer.C, Version12.STOP);
        effects.get(3).put(Timer.D, Version12.starting(Version12.target(8), square,
                Chip.prescaler(50), 120, true, true, false, Version12.NO_PARTS, new Cut(0, 1)));
        effects.get(10).put(Timer.D, new Retune(new Timing(Chip.prescaler(50), 100, true, true)));
        effects.get(19).put(Timer.D, Version12.STOP);
        Map<Register, Integer> first = new EnumMap<>(Register.class);
        first.putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        first.putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        Map<Integer, Map<Voice, Integer>> lengths = Map.ofEntries(
                Map.entry(1, Map.of(Voice.A, 3)), Map.entry(2, Map.of(Voice.B, 4)),
                Map.entry(3, Map.of(Voice.C, 8)), Map.entry(4, Map.of(Voice.A, 8)),
                Map.entry(5, Map.of(Voice.B, 16)), Map.entry(7, Map.of(Voice.C, 3)),
                Map.entry(8, Map.of(Voice.A, 16)), Map.entry(9, Map.of(Voice.B, 1)),
                Map.entry(11, Map.of(Voice.A, 1)), Map.entry(12, Map.of(Voice.B, 8)),
                Map.entry(13, Map.of(Voice.C, 16)), Map.entry(16, Map.of(Voice.A, 2)));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            Set<Voice> syncs = r == 0 ? Set.of(Voice.A, Voice.B, Voice.C) : Set.of();
            rows.add(row(r == 0 ? first : Map.of(), effects.get(r), syncs,
                    lengths.getOrDefault(r, Map.of())));
        }
        return new Version12.Tune("Syncs at a start", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** The syncs at a start of copy from frame, for the conformance kit. The
     *  core needs lookups and deferred starts.
     *
     *  <ul>
     *  <li>Timer A, syncToneA: copy from frame starts in row 1, which sets
     *      both registers of the period of voice A. A retune resets the timer
     *      in row 4, which only sets the fine register, and one in row 7
     *      resets the timer and the place in a row that sets neither. A
     *      source of four rows with a reset of the timer replaces it in row
     *      10. Copy from frame replaces that source in row 13, with a reset
     *      of the timer, in a row that only sets the coarse register.
     *  <li>Timer C, syncToneC: copy from frame starts in row 2. A retune in
     *      row 6 has the rate that runs already and no reset, so row 6 of the
     *      tune file does not set a column for it. One in row 9 resets the
     *      timer.
     *  <li>Timer D, which shares its control register with Timer C, on
     *      syncToneB: a source of four rows starts in row 3, and row 11
     *      resets its timer and place.
     *  <li>Timer B, setR10: a sample runs with a mapping from row 3, and a
     *      deferred start of a drum in row 8 replaces it.
     *  </ul>
     *
     *  <p>The rows with starts set the sync lengths 1, 3, 8 and 16. */
    static Version12.Tune startCopies() {
        Pair steps = new Pair("steps", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0), new Two(130, 1), new Two(120, 0)), 0));
        Single sample = Version12.repeating("sample", List.of(15, 13, 10, 6, 2, 0, 3, 8, 12, 14),
                0);
        Single drum = new Single("drum", Version12.once(List.of(15, 12, 9, 6)));
        Transformation inverted = new Transformation("inverted", List.of(15, 14, 13, 12, 11,
                10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0));
        int count = 24;
        List<Map<Timer, Effect>> effects = new ArrayList<>();
        List<Map<Register, Integer>> registers = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            effects.add(new EnumMap<>(Timer.class));
            registers.add(new EnumMap<>(Register.class));
        }
        effects.get(1).put(Timer.A, Version12.copying(Version12.target(25), Chip.prescaler(10), 100,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(4).put(Timer.A, new Retune(new Timing(Chip.prescaler(10), 100, true, false)));
        effects.get(7).put(Timer.A, new Retune(new Timing(Chip.prescaler(10), 90, true, true)));
        effects.get(10).put(Timer.A, Version12.starting(Version12.target(25), steps,
                Chip.prescaler(10), 100, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(13).put(Timer.A, Version12.copying(Version12.target(25), Chip.prescaler(10), 100,
                true, false, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(16).put(Timer.A, Version12.STOP);
        effects.get(2).put(Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                true, true, false, Version12.NO_PARTS, new Cut(0, 0)));
        effects.get(6).put(Timer.C, new Retune(new Timing(Chip.prescaler(10), 120, false,
                false)));
        effects.get(9).put(Timer.C, new Retune(new Timing(Chip.prescaler(10), 110, true, false)));
        effects.get(15).put(Timer.C, Version12.STOP);
        effects.get(3).put(Timer.D, Version12.starting(Version12.target(26), steps,
                Chip.prescaler(16), 90, true, true, false, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(11).put(Timer.D, new Retune(new Timing(Chip.prescaler(16), 90, true, true)));
        effects.get(17).put(Timer.D, Version12.STOP);
        effects.get(3).put(Timer.B, Version12.starting(Version12.target(10), sample,
                Chip.prescaler(10), 80, true, true, false, Version12.mapping(inverted),
                new Cut(0, 9)));
        effects.get(8).put(Timer.B, Version12.starting(Version12.target(10), drum,
                Chip.prescaler(10), 80, false, true, true, Version12.NO_PARTS, new Cut(0, 3)));
        effects.get(14).put(Timer.B, Version12.STOP);
        registers.get(0).putAll(Map.of(Register.R0, 200, Register.R1, 1, Register.R2, 100,
                Register.R3, 0, Register.R4, 50, Register.R5, 2, Register.R7, 56));
        registers.get(0).putAll(Map.of(Register.R8, 15, Register.R9, 15, Register.R10, 15));
        registers.get(1).putAll(Map.of(Register.R0, 180, Register.R1, 1));
        registers.get(2).putAll(Map.of(Register.R4, 90, Register.R5, 0));
        registers.get(4).put(Register.R0, 150);
        registers.get(9).put(Register.R5, 1);
        registers.get(13).put(Register.R1, 2);
        Map<Integer, Map<Voice, Integer>> lengths = Map.ofEntries(
                Map.entry(1, Map.of(Voice.A, 8)), Map.entry(2, Map.of(Voice.C, 16)),
                Map.entry(3, Map.of(Voice.B, 3)), Map.entry(4, Map.of(Voice.A, 1)),
                Map.entry(7, Map.of(Voice.A, 16)), Map.entry(9, Map.of(Voice.C, 8)),
                Map.entry(10, Map.of(Voice.A, 1)), Map.entry(11, Map.of(Voice.B, 16)),
                Map.entry(13, Map.of(Voice.A, 16)));
        List<Row> rows = new ArrayList<>();
        for (int r = 0; r < count; r++) {
            Set<Voice> syncs = r == 0 ? Set.of(Voice.A, Voice.B, Voice.C) : Set.of();
            rows.add(row(registers.get(r), effects.get(r), syncs,
                    lengths.getOrDefault(r, Map.of())));
        }
        return new Version12.Tune("Syncs at a start of copies", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** {@link #targets} with another operation in row {@code at} on timer
     *  {@code timer}. */
    static Version12.Tune changed(int at, Timer timer, Effect effect) {
        List<Row> rows = new ArrayList<>(targets().table().rows());
        Map<Timer, Effect> effects = new EnumMap<>(Timer.class);
        effects.putAll(rows.get(at).effects());
        effects.put(timer, effect);
        rows.set(at, new Row(rows.get(at).registers(), effects, rows.get(at).syncs(), Map.of()));
        return new Version12.Tune("Sync squares", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    /** Copy from frame on syncToneC with a mapping, which rule 2(k) does not
     *  allow yet (SPEC.md section 8). */
    static Version12.Tune throughATransformation() {
        Transformation up = new Transformation("coarse up", List.of(1, 2, 3, 4, 5, 6, 7, 8,
                9, 10, 11, 12, 13, 14, 15, 15));
        return changed(4, Timer.C, Version12.copying(Version12.target(27), Chip.prescaler(10), 120,
                true, true, false, Version12.mapping(new Identity(), up), new Cut(0, 0)));
    }

    /** The source of two rows on syncToneB with a cut of its second row. */
    static Version12.Tune underACut() {
        Pair pulse = new Pair("pulse", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0)), 0));
        return changed(3, Timer.B, Version12.starting(Version12.target(26), pulse,
                Chip.prescaler(10), 80, true, true, false, Version12.NO_PARTS, new Cut(1, 1)));
    }

    /** The source of two rows on syncToneB with a deferred start. */
    static Version12.Tune deferred() {
        Pair pulse = new Pair("pulse", Version12.repeating(List.of(new Two(150, 0),
                new Two(140, 0)), 0));
        return changed(3, Timer.B, Version12.starting(Version12.target(26), pulse,
                Chip.prescaler(10), 80, true, true, true, Version12.NO_PARTS, new Cut(0, 1)));
    }

    @Test
    void aTargetOfASyncThroughATransformationOrUnderACutIsALaterVersions() {
        assertEquals("row 3: syncToneB starts deferred, which this version leaves to a later"
                + " one (SPEC.md section 8)", assertThrows(IllegalArgumentException.class,
                        () -> ConformanceTest.schema(deferred())).getMessage());
        assertEquals("row 4: the mapping maps syncToneC through a transformation, which this"
                + " version leaves to a later one (SPEC.md section 8)",
                assertThrows(IllegalArgumentException.class,
                        () -> ConformanceTest.schema(throughATransformation())).getMessage());
        assertEquals("row 3: syncToneB runs under a cut, which this version leaves to a later"
                + " one (SPEC.md section 8)", assertThrows(IllegalArgumentException.class,
                        () -> ConformanceTest.schema(underACut())).getMessage());
    }

    /** A tune as YMXS text, in which Timer A plays a source of two columns,
     *  with a start in each row where {@code targets} has a target and with
     *  {@code parts} as its other columns. */
    private static String pulse(String repeat, int divisor, List<Integer> targets,
                                String parts) {
        String timer = "";
        for (Map.Entry<String, Integer> one : Map.of("source", 1, "prescaler", divisor,
                "count", 250, "timerReset", 1, "placeReset", 1).entrySet()) {
            timer += "\"" + one.getKey() + "\":"
                    + targets.stream().map(on -> on < 0 ? -1 : one.getValue()).toList() + ",";
        }
        String rest = ",-" + (targets.size() - 1) + "]";
        return "{\"format\":\"ymxs\",\"version\":15,\"tunes\":[{\"title\":\"t\",\"composer\":\"\","
                + "\"writer\":\"\",\"rate\":50,\"rows\":" + targets.size() + ",\"repeat\":" + repeat
                + ",\"sources\":[{\"name\":\"s\",\"repeat\":0,"
                + "\"values\":[[200,1],[100,1],[150,2],[80,1]]}],\"transformations\":["
                + "{\"name\":\"half\",\"entries\":[0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7]}],"
                + "\"registers\":{\"r7\":[62" + rest + ",\"r8\":[15" + rest + "},"
                + "\"timerA\":{" + timer + "\"target\":" + targets + "," + parts + "}}]}";
    }

    /** Five tunes with a cut or a mapping after a sync. In {@code wrap} the
     *  sync runs over the wrap to the cut, and in {@code defer} it can run
     *  until the switch of the deferred start before the cut. In the others
     *  a stop or a restore has ended the sync. */
    static Map<String, String> cutsAfterASync() {
        String cut = "\"first\":[-1,-1,1,-1],\"last\":[-1,-1,2,-1]";
        Map<String, String> out = new LinkedHashMap<>();
        out.put("wrap", pulse("2", 64, List.of(14, -1, -1, -1, 25, -1),
                "\"first\":[-1,-1,1,-3],\"last\":[-1,-1,2,-3]"));
        out.put("defer", pulse("null", 200, List.of(25, 14, -1, -1),
                "\"deferred\":[-1,1,-1,-1]," + cut));
        out.put("stopped", pulse("null", 64, List.of(25, -1, -1, 14),
                "\"stop\":[-1,1,-1,-1]," + cut));
        out.put("mapped", pulse("null", 64, List.of(25, -1, -1, 14),
                "\"stop\":[-1,1,-1,-1],\"mapping\":{\"r1\":[-1,-1,1,-1]}"));
        out.put("restored", pulse("null", 64, List.of(25, -1, -1, 14),
                "\"claimRestore\":[1,2,1,-1],\"mapping\":{\"r1\":[-1,-1,1,-1]}," + cut));
        return out;
    }

    /** A new cut is an error where the effect can run on a sync target, in the
     *  first pass or in the loop. After a stop or a restore, a cut and a
     *  mapping are for the next start. */
    @Test
    void aCutAfterASyncIsAnErrorUntilTheSyncHasEnded() {
        cutsAfterASync().forEach((name, structure) -> {
            for (int unit = 1; unit <= 2; unit++) {
                Padding.Padded padded = Padding.toUnit(org.ymxs.Text.read(structure).tunes()
                        .get(0), unit, new Report());
                if (name.equals("wrap") || name.equals("defer")) {
                    assertEquals("row 2: syncToneA runs under a cut, which this version leaves"
                            + " to a later one (SPEC.md section 8)",
                            assertThrows(IllegalArgumentException.class,
                                    () -> Schema.of(padded), name).getMessage(), name);
                } else {
                    Columns columns = Schema.of(padded).columns();
                    assertEquals(!name.equals("mapped"), columns.cuts.size() == 1, name);
                    assertEquals(!name.equals("stopped"),
                            columns.transformations.size() == 1, name);
                }
            }
        });
    }

    /** A start on each target of a sync: the target column must have 25 to
     *  27, the source of two rows must be source 1 and copy from frame source
     *  2, and the record must have the same (SPEC.md 2.1, 7.3). */
    @Test
    void aStartOnATargetOfASyncIsTwentyFiveToTwentySeven() {
        byte[] file = ConformanceTest.schema(targets()).file();
        TuneFile read = TuneFile.read(file);
        assertEquals(Tune.SYNC, read.version());
        assertEquals(0x80 | 25, read.table().column(Columns.EFFECT)[1] & 0xFF);
        assertEquals(0x80 | 26, read.table().column(Columns.EFFECT + 8)[3] & 0xFF);
        assertEquals(0x80 | 27, read.table().column(Columns.EFFECT + 12)[4] & 0xFF);
        String record = new String(Trace.record(file, 8), StandardCharsets.UTF_8);
        assertTrue(record.contains("\"0\":{\"target\":25,\"source\":2,"), record);
    }

    /** A tune that syncs voice B only in its frames, in rows 0 and 2, and
     *  sets R3 only in row 0. */
    static Version12.Tune frames() {
        List<Row> rows = List.of(
                new Row(Map.of(Register.R2, 100, Register.R3, 1), Map.of(), Set.of(Voice.B), Map.of()),
                new Row(Map.of(Register.R2, 90), Map.of(), Set.of(), Map.of()),
                new Row(Map.of(), Map.of(), Set.of(Voice.B), Map.of()),
                new Row(Map.of(), Map.of(), Set.of(), Map.of()));
        return new Version12.Tune("Sync at frames", "", "SyncTest", 50,
                Version12.repeating(rows, 0));
    }

    static byte[] file() {
        return ConformanceTest.schema(tune()).file();
    }

    /** The index entry of source n in a file of version 13, where the first
     *  is 1. */
    private static int entry(byte[] file, int n) {
        return Tune.getLong(file, Tune.indexAt(Tune.SYNC) + 4 * (n - 1));
    }

    @Test
    void aTuneThatSyncsIsVersionThirteen() {
        byte[] file = file();
        assertEquals(Tune.SYNC, Tune.getWord(file, 4));
        assertEquals(Columns.COPIES | Columns.DEFERS | 0x05, file[Tune.EFFECTS_AT] & 0xFF,
                "effects 0 and 2, a deferred start, and copy from frame");
        assertEquals(3, file[Tune.COUNT_AT] & 0xFF, "two tables and copy from frame");
        assertEquals(0, entry(file, 3), "index entry S is copy from frame");
        TuneFile read = TuneFile.read(file);
        assertEquals(Tune.SYNC, read.version());
        assertTrue(Columns.syncs(read.effects()) && read.copies());
        assertEquals(Columns.C, read.table().columns(), "no mapping and no cut columns");
        byte[] a = read.table().column(1);
        byte[] b = read.table().column(3);
        byte[] c = read.table().column(5);
        assertEquals(0x80 | Columns.SYNC | 1, a[0] & 0xFF, "row 0 sets R1 to 1 and syncs A");
        assertEquals(0x80 | Columns.SYNC | 0, b[0] & 0xFF, "row 0 sets R3 to 0 and syncs B");
        assertEquals(Columns.SYNC, b[3] & 0xFF, "row 3 syncs B and leaves R3 unset");
        assertEquals(Columns.SYNC, a[5] & 0xFF, "row 5 syncs A and leaves R1 unset");
        assertEquals(Columns.SYNC, c[6] & 0xFF, "row 6 syncs C while Timer B runs on it");
        assertEquals(0, a[1] & 0xFF, "row 1 syncs no voice");
    }

    @Test
    void aTuneThatSyncsAtItsFrameAloneIsVersionThirteenWithBitSevenClear() {
        byte[] file = ConformanceTest.schema(frames()).file();
        assertEquals(Tune.SYNC, Tune.getWord(file, 4));
        assertEquals(0, file[Tune.EFFECTS_AT] & 0xFF, "no effect, and no copy from frame");
        assertEquals(0, file[Tune.COUNT_AT] & 0xFF);
        TuneFile read = TuneFile.read(file);
        assertEquals(Columns.C, read.table().columns());
        assertEquals(0x80 | Columns.SYNC | 1, read.table().column(3)[0] & 0xFF);
        assertEquals(Columns.SYNC, read.table().column(3)[2] & 0xFF);
    }

    @Test
    void theRecordListsTheVoicesEachRowSyncs() {
        String record = new String(Trace.record(file(), 16), StandardCharsets.UTF_8);
        List<String> lines = record.lines().toList();
        assertTrue(lines.get(0).startsWith("{\"rate\":50,\"effects\":149,\"sources\":["),
                lines.get(0));
        assertTrue(lines.get(1).contains("},\"s\":[\"A\",\"B\",\"C\"],\"e\":{}}"), lines.get(1));
        assertTrue(!lines.get(2).contains("\"s\""), "row 1 syncs no voice: " + lines.get(2));
        assertTrue(lines.get(4).contains("{\"2\":90},\"s\":[\"B\"],"),
                "a voice whose sync the frame leaves to an effect: " + lines.get(4));
        assertTrue(lines.get(6).contains("{\"0\":150},\"s\":[\"A\",\"C\"],"), lines.get(6));
    }

    /** Version 15: after the columns of version 13 there is a column with the
     *  sync length less 1 for each voice, which a player reads in every row.
     *  The record has the lengths after s. A tune in which all lengths are 1
     *  stays version 13 (SPEC.md 1.12.2, 3.3.5, 7.3). */
    @Test
    void aTuneOfSyncLengthsIsVersionFifteen() {
        byte[] file = ConformanceTest.schema(lengths()).file();
        assertEquals(Tune.LENGTH, Tune.getWord(file, 4));
        TuneFile read = TuneFile.read(file);
        assertEquals(Tune.LENGTH, read.version());
        assertTrue(Columns.syncs(read.effects()) && Columns.lengths(read.effects()));
        assertEquals(Columns.C + 3, read.table().columns());
        byte[] a = read.table().column(Columns.C);
        byte[] b = read.table().column(Columns.C + 1);
        byte[] c = read.table().column(Columns.C + 2);
        assertEquals(1, a[2], "row 2 syncs A for 2 steps");
        assertEquals(0, a[1], "row 1 has a sync length of 1");
        assertEquals(2, b[3], "row 3 syncs B for 3 steps");
        assertEquals(7, a[7], "row 7 syncs A for 8 steps");
        assertEquals(15, b[4], "row 4 syncs B for 16 steps");
        assertEquals(10, c[5], "row 5 syncs C for 11 steps");
        assertEquals(2, c[14], "row 14 sets C's sync length without a sync");
        assertEquals(Columns.SYNC, read.table().column(1)[2] & 0xFF,
                "row 2 syncs A, bit 4 unassigned");
        List<String> lines = new String(Trace.record(file, 16), StandardCharsets.UTF_8)
                .lines().toList();
        assertTrue(lines.get(3).contains(",\"s\":[\"A\"],\"lengths\":{\"A\":2},\"e\":"),
                lines.get(3));
        assertTrue(lines.get(15).contains("},\"lengths\":{\"C\":3},\"e\":"), lines.get(15));
        assertTrue(lines.get(11).contains(",\"s\":[\"B\"],\"lengths\":{\"A\":16,\"B\":8},"),
                lines.get(11));
        assertTrue(lines.get(5).contains(",\"s\":[\"B\"],\"lengths\":{\"B\":16},"),
                lines.get(5));
        assertTrue(!lines.get(2).contains("\"lengths\""), "row 1 has none: " + lines.get(2));
        assertEquals(Tune.SYNC, Tune.getWord(ConformanceTest.schema(tune()).file(), 4),
                "a tune whose rows have no sync length above 1 stays version 13");
    }

    /** Version 14: a reader must read it, and the writer writes such a tune
     *  as version 15. Bit 4 of a coarse column is a sync length of 2, which
     *  the record has as even after s (SPEC.md 1.12.2, 3.3.5, 7.3). */
    @Test
    void aFileOfVersionFourteenReadsBitFourAsASyncLengthOfTwo() {
        Schema.Made made = Schema.of(Version12.read(tune()));
        Columns was = made.columns();
        byte[][] column = new byte[was.count()][];
        for (int i = 0; i < column.length; i++) {
            column[i] = was.column[i].clone();
        }
        column[1][0] |= (byte) Columns.EVEN;
        column[5][2] |= (byte) Columns.EVEN;
        Columns even = new Columns(column, was.repeat, was.effects | Columns.EVENS,
                was.transformations, was.cuts);
        byte[] file = Tune.write(even, made.sources(), made.rate(), 1, Tune.CHOOSE,
                new Report()).file();
        TuneFile read = TuneFile.read(file);
        assertEquals(Tune.EVEN, read.version());
        Replay model = new Replay(read.table(), read.effects());
        model.step();
        assertEquals(List.of(2, 1, 1), List.of(model.lengths[0], model.lengths[1],
                model.lengths[2]));
        List<String> lines = new String(Trace.record(file, 4), StandardCharsets.UTF_8)
                .lines().toList();
        assertTrue(lines.get(1).contains(",\"s\":[\"A\",\"B\",\"C\"],\"even\":[\"A\"],\"e\":"),
                lines.get(1));
        assertTrue(lines.get(3).contains("\"even\":[\"C\"]"), lines.get(3));
        assertTrue(!lines.get(1).contains("lengths"), lines.get(1));
    }

    /** Files of version 13 with an error, each with the message that a reader
     *  must report (SPEC.md 3.3.4). {@code ParityTest} reads each in both
     *  trees. */
    static Map<String, byte[]> wrong() {
        byte[] file = file();
        Map<String, byte[]> out = new LinkedHashMap<>();
        byte[] table = file.clone();
        Tune.putLong(table, Tune.indexAt(Tune.SYNC) + 8, entry(file, 1));
        out.put("version 13 with source 3 other than copy from frame", table);
        byte[] later = file.clone();
        Tune.putWord(later, 4, Tune.PITCH_CUT + 1);
        out.put("version 19 is not " + Tune.READS, later);
        byte[] eleven = CutTest.file();
        eleven[Tune.EFFECTS_AT] |= (byte) Columns.COPIES;
        out.put("version 11 with bit 7 of the effects used set", eleven);
        return out;
    }

    @Test
    void aFileOfVersionThirteenWrittenWrongIsOneLine() {
        for (Map.Entry<String, byte[]> one : wrong().entrySet()) {
            assertEquals(one.getKey(), assertThrows(IllegalArgumentException.class,
                    () -> TuneFile.read(one.getValue())).getMessage());
        }
    }

    /** The binder uses the layout of the columns for a tune of version 13,
     *  which is version 9 for this one, without mappings and cuts. The byte
     *  with the effects must be that of the file, the index must have the S -
     *  1 tables, and bit 7 of byte 10 must be set. For a tune of version 12
     *  that bit must be clear (BINARIES.md 1.2). */
    @Test
    void theBinderMarksATuneThatSyncs() {
        byte[] tune = file();
        byte[] bound = Bound.of(tune);
        assertEquals(Tune.UNMAPPED, Tune.getWord(bound, 4));
        assertEquals(tune[Tune.EFFECTS_AT], bound[Tune.EFFECTS_AT]);
        assertEquals(2, bound[Tune.COUNT_AT]);
        assertEquals(Bound.SYNC_MARK, bound[Bound.SYNC_AT] & Bound.SYNC_MARK);
        assertEquals(tune[Bound.SYNC_AT + 1], bound[Bound.SYNC_AT + 1], "byte 11 as it is");
        byte[] frames = Bound.of(ConformanceTest.schema(frames()).file());
        assertEquals(Tune.UNMAPPED, Tune.getWord(frames, 4));
        assertEquals(Bound.SYNC_MARK, frames[Bound.SYNC_AT] & Bound.SYNC_MARK);
        byte[] copies = Bound.of(CopyTest.file());
        assertEquals(0, copies[Bound.SYNC_AT] & Bound.SYNC_MARK, "a tune of version 12");
        assertEquals(0, bound[Bound.SYNC_AT] & Bound.LENGTH_MARK, "a tune of version 13");
        byte[] lengths = Bound.of(ConformanceTest.schema(lengths()).file());
        assertEquals(Bound.SYNC_MARK | Bound.LENGTH_MARK, lengths[Bound.SYNC_AT] & 0xC0,
                "a tune of version 15");
    }
}
