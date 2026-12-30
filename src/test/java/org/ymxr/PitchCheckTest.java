package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.ymxs.YMXS.Cut;

/** Tests the check of a tune file with a pitch block ({@link PitchCheck}, SPEC.md
 *  6.2, rule 7). The cases are those of {@code go/internal/check/pitch_test.go}. */
final class PitchCheckTest {

    private static final int COARSE = Pitch.SET | Pitch.COARSE;
    private static final int IMMEDIATE = 0x80 | Columns.TIMER_RESET;
    private static final int LATER = 0x80 | Columns.DEFERRED;

    /** A tune with a pitch block, which a case changes. */
    private static final class PitchTune {
        final Columns built;
        final byte[][] column;
        final List<Sources.Source> sources = new ArrayList<>(BuiltTunes.pitchSources().all());
        final List<List<Integer>> detunes;
        final List<Pitch.Pair> pairs;
        final List<Cut> cuts;
        Claims claims = Claims.NONE;

        PitchTune(Columns built) {
            this.built = built;
            column = built.column;
            detunes = new ArrayList<>(built.pitch.detunes());
            pairs = new ArrayList<>(built.pitch.pairs());
            cuts = new ArrayList<>(built.cuts);
        }

        /** Sets the pitch columns of an effect. {@code high} has the set bit
         *  and the coarse bit, or is 0 to clear the three columns. */
        void note(int row, int effect, int high, int note, int detune) {
            int at = Columns.pitch(built.effects) + effect;
            column[at][row] = (byte) detune;
            column[at + 4][row] = (byte) (high | note >> 8);
            column[at + 8][row] = (byte) note;
        }

        /** Sets the three flags of a pair, of which the first one is 1. */
        void flags(int number, boolean cuts, boolean waits, boolean again) {
            Pitch.Pair old = pairs.get(number - 1);
            pairs.set(number - 1, new Pitch.Pair(old.effect(), old.source(), old.target(),
                    old.levels(), old.list(), cuts, waits, again));
        }

        /** Sets the target, the source, the control and the count of an
         *  effect. */
        void effect(int row, int effect, int... values) {
            for (int c = 0; c < values.length; c++) {
                column[Columns.EFFECT + 4 * effect + c][row] = (byte) values[c];
            }
        }

        /** Replaces a source by one with these columns. */
        void source(int number, int repeat, int[]... columns) {
            byte[][] values = new byte[columns.length][];
            for (int c = 0; c < values.length; c++) {
                values[c] = bytes(columns[c]);
            }
            Sources.Source old = sources.get(number - 1);
            sources.set(number - 1, new Sources.Source(old.kind(), 0, values, repeat));
        }

        byte[] file() {
            Columns columns = new Columns(column, built.repeat, built.effects,
                    built.transformations, cuts, Claims.NONE,
                    new Pitch(built.pitch.scales(), pairs, built.pitch.lists(), detunes));
            return Tune.write(columns, new Sources(sources), 50, 1, 256, Tune.packers(),
                    new Report(), "pitch").file();
        }

        List<String> lines() {
            return Check.places(TuneFile.read(file()).withClaims(claims));
        }
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = (byte) values[i];
        }
        return out;
    }

    private static final Sources.Source OTHER =
            Sources.Source.of(Effects.SID, 0, bytes(15, 10, 5, 0x80), 0);

    /** Each case with its lines. In {@link BuiltTunes#pitched} Timers A and B
     *  play a tone and Timer D the buzzer. It repeats from row 4. */
    private static Map<Consumer<PitchTune>, List<String>> cases() {
        Map<Consumer<PitchTune>, List<String>> out = new LinkedHashMap<>();
        out.put(p -> { }, List.of());
        // the pitch block and its sources
        out.put(p -> p.source(2, 0, new int[] {0, 0, 1, 0x81}, new int[4]),
                List.of("source 2 has 2 columns, and a pitch source has 1"));
        out.put(p -> p.source(2, 0, new int[] {0x80}),
                List.of("source 2 has 1 row, and a pitch source has 2 to 64"));
        int[] rows = new int[65];
        rows[64] = 0x81;
        out.put(p -> p.source(2, 0, rows),
                List.of("source 2 has 65 rows, and a pitch source has 2 to 64"));
        out.put(p -> p.source(2, 4, new int[] {0, 0, 1, 0x81}),
                List.of("source 2 plays once, and a pitch source repeats from row 0"));
        out.put(p -> p.source(2, 1, new int[] {0, 0, 1, 0x81}),
                List.of("source 2 repeats from row 1, and a pitch source repeats from row 0"));
        out.put(p -> p.source(2, 0, new int[] {0x80, 0, 1, 1}),
                List.of("source 2 row 0 is a marker", "source 2 row 3 is not the marker"));
        out.put(p -> {
            p.source(2, 0, new int[] {0, 2, 1, 0x81});
            p.source(3, 0, new int[] {0x08, 0x1A, 0x2C, 0xBE});
        }, List.of("source 2 row 1 has level 2, and its pair has 2 levels",
                "source 3 row 3 has level 3, and its pair has 3 levels"));
        out.put(p -> {
            p.detunes.set(2, List.of(6, -6));
            p.detunes.set(4, List.of(20, 0, -20));      // the buzzer can have any
        }, List.of("detune 0 of pair 3 has a lower entry for level 1 than for level 0, and the"
                + " levels of a tone are in the order of their entries"));
        // the starts
        out.put(p -> p.effect(3, 0, 0, 0x83),
                List.of("3: effect 0 starts source 3 on target 31, and the pitch block does not"
                        + " have this pair"));
        out.put(p -> p.effect(8, 2, 0x80 | 32),
                List.of("8: effect 2 starts source 1 on target 32, and its pair is for target 33"));
        out.put(p -> p.effect(3, 0, 0, 0x84),
                List.of("3: effect 0 starts source 4, and the file has 3 sources"));
        out.put(p -> p.effect(3, 0, 0, 0x82, 0x80 | Columns.DEFERRED | 5),
                List.of("3: effect 0 defers the start of source 2, and a start from or to a pitch"
                        + " source is immediate"));
        out.put(p -> {
            p.sources.add(OTHER);
            p.effect(8, 2, 0x80 | 10, 0x84);
            p.note(8, 2, 0, 0, 0);
        }, List.of("8: effect 2 starts source 4 at the place of source 1, and only one of the two"
                + " is a pitch source"));
        out.put(p -> {
            p.sources.add(OTHER);
            p.effect(8, 2, 0x80 | 10, 0x84, IMMEDIATE | Columns.PLACE_RESET | 6);
            p.note(8, 2, 0, 0, 0);
            p.effect(4, 2, 0x80 | 33, 0x81, IMMEDIATE | 6);     // only in the loop
        }, List.of("4: effect 2 starts source 1 at the place of source 4, and only one of the two"
                + " is a pitch source"));
        out.put(p -> p.note(3, 0, 0, 0, 0),
                List.of("3: effect 0 starts source 2, and its note is unset"));
        // the notes
        out.put(p -> {
            p.note(6, 2, COARSE, 100, 0);               // the row that stops it
            p.note(7, 2, COARSE, 100, 0);
            p.note(7, 3, COARSE, 100, 0);               // an effect without a start
        }, List.of("6: effect 2 sets its note, and it does not run a pitch source",
                "7: effect 2 sets its note, and it does not run a pitch source",
                "7: effect 3 sets its note, and it does not run a pitch source"));
        out.put(p -> {
            p.claims = new Claims(2, List.of(new Claims.Entry(9, 1, true),
                    new Claims.Entry(11, 1, false)));
            p.column[11][10] = 1;                       // the restore leaves R11 to the rows
        }, List.of("11: effect 1 sets its note, and it does not run a pitch source"));
        out.put(p -> {
            p.note(3, 0, COARSE, 240, 1);
            p.note(10, 0, COARSE, 256, 2);
        }, List.of("3: effect 0 selects detune 1, and the list of source 2 has 1 detune",
                "10: effect 0 selects detune 2, and the list of source 1 has 2 detunes"));
        out.put(p -> {
            p.note(7, 0, COARSE, 5, 0);
            p.note(10, 0, COARSE, 420, 0);
            p.note(11, 1, COARSE, 141, 0);
        }, List.of("7: effect 0 selects entry -7 for level 0, and the scale has 425 entries",
                "10: effect 0 selects entry 432 for level 3, and the scale has 425 entries",
                "11: effect 1 selects entry 181 for level 2, and the scale has 181 entries"));
        out.put(p -> {
            p.note(2, 0, Pitch.SET, 100, 0);            // 888 to 755 for level 2
            p.note(3, 0, Pitch.SET, 240, 0);
            p.note(9, 1, Pitch.SET, 140, 0);
        }, List.of("2: effect 0 sets its note with a coarse bit of 0, and the coarse half of"
                        + " level 2 changes",
                "3: effect 0 sets its note with a coarse bit of 0, and it starts source 2",
                "9: effect 1 sets its note with a coarse bit of 0, and it resets the place"));
        out.put(p -> {
            p.source(3, 0, new int[] {0x18, 0x1A, 0x1C, 0x9E});
            p.note(2, 1, Pitch.SET, 140, 0);            // 349 to 281
        }, List.of("2: effect 1 sets its note with a coarse bit of 0, and source 3 has one level"));
        out.put(p -> {
            p.effect(3, 0, 0, 0);
            p.effect(4, 0, 0, 0, 0, 0);
            p.note(4, 0, Pitch.SET, 241, 0);            // after 240 in row 3, and 300 in row 11
        }, List.of("4: effect 0 sets its note with a coarse bit of 0, and the coarse half of"
                + " level 0 changes"));
        // the registers of the targets
        out.put(p -> {
            p.column[0][5] = 1;
            p.column[1][5] = (byte) 0x81;
            p.column[4][5] = 1;
            p.column[12][5] = 1;
            p.column[13][5] = (byte) 0x88;              // R13 is without this rule
            p.column[5][6] = (byte) 0x81;               // the row that stops effect 2
        }, List.of("5: R0's column is set while effect 0 runs on it",
                "5: R1's column is set while effect 0 runs on it",
                "5: R12's column is set while effect 1 runs on it",
                "5: R4's column is set while effect 2 runs on it"));
        return out;
    }

    /** The start of effect 1 in row 5 waits for up to 240,000 cycles, which is
     *  until row 9. That row changes the note and the cut. */
    private static void waits(PitchTune p) {
        p.column[Columns.EFFECT + 7][4] = (byte) 240;
        p.effect(5, 1, 0, 0x83, LATER | 7);
        p.note(5, 1, COARSE, 100, 0);
        p.effect(9, 1, 0, 0, 0);
        p.flags(4, true, true, true);
    }

    /** The same without the changes of row 9, so that the check has no
     *  line. */
    private static void waitsOnly(PitchTune p) {
        waits(p);
        p.column[Columns.CUT + 1][9] = 0;
        p.note(9, 1, 0, 0, 0);
    }

    /** That start is one of source 4 on a volume here, and row 8 starts this
     *  source again without a reset of the place. */
    private static void volume(PitchTune p) {
        waits(p);
        p.effect(5, 1, 0x80 | 8, 0x84);
        p.effect(8, 1, 0, 0x84, 0x80 | 7);
        p.column[Columns.CUT + 1][9] = 0;
        for (int row : new int[] {5, 9, 11}) {
            p.note(row, 1, 0, 0, 0);
        }
    }

    /** Each case of version 18 with its lines. In {@link BuiltTunes#pitchedParts}
     *  pairs 1 and 3 are sources 1 and 2 on effect 0, and pair 4 is source 3 on
     *  effect 1. Source 4 is one of another kind. */
    private static Map<Consumer<PitchTune>, List<String>> parts() {
        Map<Consumer<PitchTune>, List<String>> out = new LinkedHashMap<>();
        int cut = Columns.CUT;
        out.put(p -> { }, List.of());
        // the cuts
        out.put(p -> p.cuts.set(2, new Cut(4, 8)),
                List.of("2: effect 0 runs source 1 of 8 rows under cut 3, rows 4 to 8"));
        out.put(p -> p.note(2, 0, 0, 0, 0),
                List.of("2: effect 0 changes the cut of source 1, and its note is unset"));
        out.put(p -> {
            p.column[cut][1] = (byte) 0x82;             // the rows that run, without a note
            p.column[cut + 1][1] = (byte) 0x80;
            p.note(1, 0, 0, 0, 0);
        }, List.of());
        out.put(p -> p.note(2, 0, Pitch.SET, 40, 0),    // the note of row 1
                List.of("2: effect 0 sets its note with a coarse bit of 0, and it changes the"
                        + " cut"));
        out.put(p -> {
            p.cuts.set(2, new Cut(3, 4));
            p.column[cut][4] = (byte) 0x83;
            p.note(7, 0, Pitch.SET, 161, 1);            // after 160 in row 4
        }, List.of("7: effect 0 sets its note with a coarse bit of 0, and source 1 has one level"
                + " under cut 3"));
        // the flags of the pairs
        out.put(p -> {
            for (int k = 1; k <= p.pairs.size(); k++) {
                p.flags(k, false, false, false);
            }
        }, List.of("0: effect 0 runs source 1 under a cut, and bit 15 of its pair is 0",
                "3: effect 0 defers a start from or to source 1, and bit 15 of its pair is 0",
                "3: effect 0 defers a start from or to source 2, and bit 15 of its pair is 0",
                "3: effect 0 defers a start while source 1 runs, and bit 14 of its pair is 0",
                "9: effect 1 runs source 3 under a cut, and bit 15 of its pair is 0"));
        out.put(p -> p.flags(2, false, true, false),
                List.of("pair 2 has bit 14 set, and its bit 15 is 0"));
        out.put(p -> {
            waitsOnly(p);
            p.flags(4, true, false, true);
        }, List.of("pair 4 has bit 13 set, and its bit 14 is 0",
                "5: effect 1 defers a start while source 3 runs, and bit 14 of its pair is 0"));
        out.put(p -> {
            waitsOnly(p);
            p.flags(4, true, true, false);
        }, List.of("5: effect 1 defers another start of source 3, which runs, and bit 13 of its"
                + " pair is 0"));
        out.put(p -> {
            waitsOnly(p);
            p.effect(5, 1, 0x80 | 8, 0x84);             // one of source 4 between the two
            p.note(5, 1, 0, 0, 0);
            p.effect(6, 1, 0x80 | 34, 0x83, LATER | 7);
            p.note(6, 1, COARSE, 100, 0);
            p.flags(4, true, true, false);
        }, List.of("6: effect 1 defers another start of source 3, which runs, and bit 13 of its"
                + " pair is 0"));
        // the rows in which a start can still wait
        out.put(p -> waitsOnly(p), List.of());
        out.put(p -> {
            waits(p);
            p.note(11, 1, 0, 0, 0);
        }, List.of("9: effect 1 sets its note while the start of row 5 can still wait, and that"
                        + " start is from or to a pitch source",
                "9: effect 1 sets its cut while the start of row 5 can still wait, and that start"
                        + " is from or to a pitch source"));
        out.put(p -> {
            waitsOnly(p);
            p.column[cut + 1][10] = (byte) 0x81;
            p.note(10, 1, COARSE, 140, 0);
        }, List.of());
        out.put(p -> {
            waitsOnly(p);
            p.effect(8, 1, 0, 0, 0x80 | Columns.PLACE_RESET | 7);
        }, List.of("11: effect 1 sets its note while the start of row 5 can still wait, and that"
                + " start is from or to a pitch source"));
        out.put(p -> {
            waits(p);
            p.column[Columns.EFFECT + 7][4] = 120;
            p.effect(5, 1, 0, 0x83, LATER | 7, 240);
            p.effect(6, 1, 0, 0, 0x80 | Columns.TIMER_RESET | 7); // writes the kept count
            p.note(11, 1, 0, 0, 0);
        }, List.of("9: effect 1 sets its note while the start of row 5 can still wait, and that"
                        + " start is from or to a pitch source",
                "9: effect 1 sets its cut while the start of row 5 can still wait, and that start"
                        + " is from or to a pitch source"));
        out.put(p -> {
            waits(p);
            p.effect(5, 1, 0, 0x83, LATER | 7, 60);
            p.effect(6, 1, 0, 0x83);                    // leaves the rate to the timer
            p.note(6, 1, COARSE, 100, 0);
            p.effect(7, 1, 0, 0x83, LATER | 7);
            p.note(7, 1, COARSE, 100, 0);
            p.note(11, 1, 0, 0, 0);
        }, List.of("9: effect 1 sets its note while the start of row 7 can still wait, and that"
                        + " start is from or to a pitch source",
                "9: effect 1 sets its cut while the start of row 7 can still wait, and that start"
                        + " is from or to a pitch source"));
        out.put(p -> {
            waits(p);
            p.effect(5, 1, 0x80 | 8, 0x84);
            p.note(5, 1, 0, 0, 0);
            p.column[cut + 1][9] = 0;
            p.note(11, 1, 0, 0, 0);
        }, List.of("9: effect 1 sets its note while the start of row 5 can still wait, and that"
                + " start is from or to a pitch source"));
        // the place of a start after one that can still wait
        List<String> other = List.of("8: effect 1 can start source 4 at the place of source 3, and"
                + " only one of the two is a pitch source");
        out.put(p -> volume(p), other);
        out.put(p -> {
            volume(p);
            p.effect(7, 1, 0, 0x80);
        }, other);
        out.put(p -> {
            volume(p);
            p.claims = new Claims(2, List.of(new Claims.Entry(7, 1, true),
                    new Claims.Entry(8, 1, false)));
        }, other);
        out.put(p -> {
            volume(p);
            p.effect(8, 1, 0, 0x84, LATER | 7);
        }, List.of());
        // the registers of the targets, on which the first source runs up to the switch
        out.put(p -> {
            p.effect(3, 0, 0x80 | 8, 0x84);
            p.note(3, 0, 0, 0, 0);
            p.column[0][3] = 1;
        }, List.of("3: R0's column is set while effect 0 runs on it"));
        out.put(p -> {
            p.effect(3, 0, 0x80 | 8, 0x84, 0x80 | 5);   // the same at once
            p.note(3, 0, 0, 0, 0);
            p.column[0][3] = 1;
        }, List.of("3: effect 0 starts source 4 at the place of source 1, and only one of the two"
                + " is a pitch source"));
        return out;
    }

    private static PitchTune parted() {
        PitchTune tune = new PitchTune(BuiltTunes.pitchedParts());
        tune.sources.add(OTHER);
        return tune;
    }

    /** The tune files of these cases by their lines, for {@code ParityTest}. The
     *  cases with claims are left out, because the file does not have them. */
    static Map<List<String>, byte[]> wrong() {
        Map<List<String>, byte[]> out = new LinkedHashMap<>();
        cases().forEach((change, lines) ->
                wrong(new PitchTune(BuiltTunes.pitched()), change, lines, out));
        parts().forEach((change, lines) -> wrong(parted(), change, lines, out));
        return out;
    }

    private static void wrong(PitchTune tune, Consumer<PitchTune> change, List<String> lines,
                              Map<List<String>, byte[]> out) {
        change.accept(tune);
        if (!lines.isEmpty() && tune.claims.equals(Claims.NONE)) {
            out.put(lines, tune.file());
        }
    }

    /** Each condition of rule 7 has its lines (SPEC.md 6.2, 6.4). */
    @Test
    void aPitchTuneIsCheckedAgainstRule7() {
        cases().forEach((change, want) -> {
            PitchTune tune = new PitchTune(BuiltTunes.pitched());
            change.accept(tune);
            assertEquals(want, tune.lines());
        });
    }

    /** Version 18 has more conditions, for a cut of a pitch source and for a
     *  deferred start from or to one. */
    @Test
    void cutsAndDeferredStartsAreCheckedAgainstRule7() {
        parts().forEach((change, want) -> {
            PitchTune tune = parted();
            change.accept(tune);
            assertEquals(want, tune.lines());
        });
    }

    /** In version 17 a pitch source uses the whole source, so a cut that it does
     *  not have is not a fault. The next source on another target still gets it
     *  (SPEC.md 1.11.1). */
    @Test
    void aPitchSourceIsNotCheckedAgainstTheCut() {
        Columns built = BuiltTunes.pitchedCut();
        byte[][] c = built.column;
        Arrays.fill(c[Columns.CUT + 3], (byte) 0);
        for (int row : new int[] {0, 1, 3}) {           // a start, a row between two and a start
            c[Columns.CUT][row] = (byte) 0x81;
        }
        c[Columns.EFFECT][8] = (byte) (0x80 | 8);
        c[Columns.EFFECT + 1][8] = (byte) 0x84;
        c[Columns.EFFECT + 2][8] = (byte) (0x80 | Columns.PLACE_RESET | 5);
        for (int at = Columns.PITCH; at < Columns.PITCH + Pitch.COLUMNS; at += 4) {
            Arrays.fill(c[at], 8, 12, (byte) 0);        // no note of effect 0 after row 7
        }
        Columns columns = new Columns(c, built.repeat, built.effects, built.transformations,
                List.of(new Cut(1, 9)), built.claims, built.pitch);
        assertEquals(List.of("8: effect 0 runs source 4 of 4 rows under cut 1, rows 1 to 9"),
                Check.places(TuneFile.read(BuiltTunes.pitchFile(columns))));
    }
}
