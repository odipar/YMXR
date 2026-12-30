package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.ymxs.Tunes;
import org.ymxs.YMXS.Operation;
import org.ymxs.YMXS.Prescaler;
import org.ymxs.YMXS.Register;
import org.ymxs.YMXS.Row;
import org.ymxs.YMXS.Source;
import org.ymxs.YMXS.Timer;
import org.ymxs.YMXS.Transformation;

/**
 * Tests which registers a converter leaves unset because the tune is never
 * heard through them: R6 without noise, and R11 to R13 without the envelope.
 */
final class SilentTest {

    private static final Set<Integer> NOISE = Set.of(6);
    private static final Set<Integer> ENVELOPE = Set.of(11, 12, 13);

    /** The first row, which sets every register, as the first frame of a dump
     *  does. The tones of the three voices are on and the noise is off. */
    private static Map<Register, Integer> first() {
        Map<Register, Integer> out = new EnumMap<>(Register.class);
        for (Register register : Register.values()) {
            out.put(register, 9);
        }
        out.put(Register.R7, 0x38);
        return out;
    }

    private static Row row(Map<Register, Integer> registers, Map<Timer, Operation> operations) {
        return new Row(registers, operations, Set.of(), Map.of(), Set.of(), Set.of());
    }

    /** The registers that no row of the tune file sets, of the 14 that a row
     *  of the tune sets. */
    private static Set<Integer> unset(List<Source> sources, List<Transformation> transformations,
                                      Row... rows) {
        byte[][] column = Schema.of(new org.ymxs.YMXS.Tune(
                new org.ymxs.YMXS.Metadata("", "", "SilentTest"), 50, sources,
                transformations, Tunes.repeating(List.of(rows), 0))).columns().column;
        Set<Integer> out = new TreeSet<>();
        for (int c = 0; c < 14; c++) {
            boolean set = false;
            for (byte one : column[c]) {
                set |= one != 0;
            }
            if (!set) {
                out.add(c);
            }
        }
        return out;
    }

    private static Set<Integer> unset(Map<Register, Integer> first, Map<Register, Integer> next) {
        return unset(List.of(), List.of(), row(first, Map.of()), row(next, Map.of()));
    }

    /** The same for a tune of the row {@code first}, which also starts a
     *  source with these values on this register. */
    private static Set<Integer> under(Map<Register, Integer> first, Register register,
                                      int mapping, Integer... values) {
        Source source = Tunes.repeating("source", List.of(values), 0);
        return unset(List.of(source), List.of(new Transformation("envelope", List.of(0, 16)),
                        new Transformation("volumes", List.of(0, 15))),
                row(first, Map.of(Timer.A, Tunes.starting(1, Tunes.setting(register),
                        Prescaler.BY_10, 100, true, true, false, Map.of(register, mapping),
                        Tunes.whole(source)))));
    }

    private static Set<Integer> both() {
        Set<Integer> out = new TreeSet<>(NOISE);
        out.addAll(ENVELOPE);
        return out;
    }

    @Test
    void aTuneWithoutNoiseAndEnvelopeLeavesTheirRegistersUnset() {
        assertEquals(both(), unset(first(), Map.of(Register.R0, 1)));
        assertEquals(both(), unset(first(), Map.of(Register.R6, 3, Register.R11, 0,
                Register.R12, 4, Register.R13, 8)), "also where a later row sets them");
    }

    @Test
    void aVoiceWithNoiseSetsR6() {
        assertEquals(ENVELOPE, unset(first(), Map.of(Register.R7, 0x30)));
    }

    @Test
    void aVolumeFromTheEnvelopeSetsR11ToR13() {
        assertEquals(NOISE, unset(first(), Map.of(Register.R10, 16)));
    }

    /** The chip keeps R7 to R10 from before the tune, so a tune can be heard
     *  through the noise or the envelope until it sets them. */
    @Test
    void aFirstRowThatLeavesR7OrAVolumeUnsetKeepsTheRegisters() {
        Map<Register, Integer> mixer = first();
        mixer.remove(Register.R7);
        assertEquals(new TreeSet<>(Set.of(7, 11, 12, 13)), unset(mixer, Map.of()));
        Map<Register, Integer> volume = first();
        volume.remove(Register.R9);
        assertEquals(new TreeSet<>(Set.of(6, 9)), unset(volume, Map.of()));
    }

    @Test
    void anEffectCountsAsNoiseOrAsTheEnvelope() {
        assertEquals(both(), under(first(), Register.R9, 0, 15, 0), "a square");
        assertEquals(NOISE, under(first(), Register.R9, 0, 15, 16), "a volume of 16");
        assertEquals(NOISE, under(first(), Register.R13, 0, 10), "a buzzer");
        assertEquals(NOISE, under(first(), Register.R11, 0, 200), "a period of the envelope");
        assertEquals(ENVELOPE, under(first(), Register.R6, 0, 1, 2), "a period of the noise");
        assertEquals(ENVELOPE, under(first(), Register.R7, 0, 0x38), "the mixer");
        assertEquals(NOISE, under(first(), Register.R9, 1, 1, 0),
                "a transformation that can write 16");
        assertEquals(both(), under(first(), Register.R9, 2, 1, 0),
                "a transformation that writes 0 and 15");
    }

    /** The first row of a dump leaves a volume to the effect that it starts
     *  there. */
    @Test
    void anEffectInTheFirstRowSetsItsRegister() {
        Map<Register, Integer> first = first();
        first.remove(Register.R9);
        assertEquals(new TreeSet<>(Set.of(6, 9, 11, 12, 13)),
                under(first, Register.R9, 0, 15, 0));
    }
}
