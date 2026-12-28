"""pitch.py - a writer for tunes with a pitch block (a proposal, SPEC.md 8.11).

A voice is a list of frames. Each frame has a table (wave), the tone period of the note, the depth, and whether a note
begins there (begin). A frame with reset sets the place to row 0, and starts no source. A frame whose wave is None has
no pitch table: the timer stops, or runs the source in other, a target with its rows and the prescaler and count. There
are two kinds of tables:

- For a voice, a row has a level, 0 to 15. Level v plays at 2^((v - 8) / 7 * depth / 96) times the frequency of the
  note, and all periods of a cycle are moved together, so that their mean frequency is that of the note.
- For the envelope, a row has a speed and a shape. The speed r is the number of ramps that the envelope plays between
  two ticks. The envelope period is that of the note divided by 64 r. The depth scales r of each row but the first by
  depth / 96.

The writer makes the maps and the positions, and ymxr-pitch packs them. The positions are chosen for the smallest mean
error, with the tables of periods that the player makes (68k/player/pitch.S). There is one for the voices and one for
the envelope.
"""
import json
import math
import os
import subprocess

STEPS = 1024                    # the steps of an octave in the table of periods, 128 times a power of two
COARSE = 128                    # and in that of the envelope
RATIO = 45303                   # (1 - 2^(-1/128)) * 2^23, rounded
SELECT = [0, 4, 10, 16, 50, 64, 100, 200]
TARGET = 28                     # the pitch target of voice A
ENVELOPE = 3                    # in place of the voice: the envelope


def period_table(first, entries, steps):
    """The table of periods as the player makes it: first is 16.16 fixed point."""
    out, line = [0] * entries, steps // 128
    for k in range(min(steps, entries)):
        if k % line == 0:
            slope = ((first >> 16) * RATIO + ((first & 0xFFFF) * RATIO >> 16) >> 7) // line
        at = first
        for n in range(k, entries, steps):
            out[n] = (at + 0x8000) >> 16
            at >>= 1
        first -= slope
    return out


class Periods:
    """The table of periods from the longest of these to the shortest."""

    def __init__(self, periods, steps):
        self.first = self.entries = 0
        self.steps = steps
        if periods:
            self.first = round(max(periods) * 65536)
            self.entries = min(16384, round(steps * math.log2(max(periods) / min(periods))) + 2)
        self.values = period_table(self.first, self.entries, steps)

    def near(self, period):
        """The place of a period in the table, a real number."""
        return self.steps * math.log2(self.first / 65536 / period)


def marked(values):
    """The rows of a source, with the marker of the last one."""
    return values[:-1] + [values[-1] | 0x80]


def is_envelope(wave):
    return isinstance(wave[0], tuple)


def base(wave, period):
    """The period at the position of a note: that of the note, or for the envelope the one of a row with r = 1."""
    return period / 64 if is_envelope(wave) else period


def keys(wave):
    """What the period of each row depends on besides the note and the depth, from the longest period to the shortest
    for a voice. Row 0 of a table for the envelope has the same speed at every depth."""
    return [(r, k == 0) for k, (r, shape) in enumerate(wave)] if is_envelope(wave) else list(wave)


def shares(wave, depth):
    """The period of each row over that of the note, before it is rounded."""
    if is_envelope(wave):
        return [1 / (64 * r * (1 if k == 0 else max(depth, 0.01) / 96)) for k, (r, shape) in enumerate(wave)]
    r = [2 ** ((v - 8) / 7 * depth / 96) for v in wave]
    mean = sum(r) / len(r)
    return [mean / x for x in r]


class Tune:
    """The columns, the sources and the pitch block for these voices. timer(wave, period) returns the prescaler and the
    count. effects has the effect of each voice, 0 to 3 for timers A, D, B and C."""

    def __init__(self, voices, timer, effects=(0, 1, 2), volume=12, rate=50, steps=STEPS, coarse=COARSE):
        rows = len(voices[0])
        column = [[0] * rows for _ in range(30 + 12)]
        self.sources, self.pairs, self.lists, self.maps = [], [], [], []
        self.voices, self.effects, self.rows, self.rate = voices, effects, rows, rate
        number, lists, known = {}, {}, {}
        # the tables of periods: from the longest period of any frame to the shortest
        periods, self.bases = [set(), set()], set()
        for frames in voices:
            for wave, period, depth in {(tuple(f.wave), f.period, f.depth) for f in frames if f.wave}:
                each = [min(65535.0, max(1.0, period * x)) for x in shares(wave, depth)]
                if is_envelope(wave):
                    self.bases.add(base(wave, period))
                elif max(each) > 4095:
                    raise ValueError("a tone period of %.0f, and the chip has 12 bits" % max(each))
                periods[is_envelope(wave)].update(each, [base(wave, period)])
        self.tables = [Periods(periods[0], steps), Periods(periods[1], coarse)]
        self.entries = sum(one.entries for one in self.tables)
        column[7][0] = 0x80 | 56
        self.plays = []                 # for each voice and frame the periods of the rows
        for k, (frames, e) in enumerate(zip(voices, effects)):
            envelope = is_envelope(frames[0].wave)
            voice = ENVELOPE if envelope else k
            column[8 + k][0] = 0x80 | (16 if envelope else volume)
            last = pre = runs = None
            plays = []
            for i, f in enumerate(frames):
                if f.wave is None:
                    other = getattr(f, "other", None)
                    if other is None and i:
                        column[15 + 4 * e][i] = 0x80
                    elif other is not None and other != runs:
                        target, values, now = other
                        self.sources.append(dict(Target=target, Repeat=0, Rows=marked(values)))
                        column[14 + 4 * e][i] = 0x80 | target
                        column[15 + 4 * e][i] = 0x80 | len(self.sources)
                        column[16 + 4 * e][i] = 0xE0 | SELECT.index(now[0])
                        column[17 + 4 * e][i] = now[1]
                    last, pre, runs = None, None, other
                    plays.append(None)
                    continue
                runs = None
                wave, now = tuple(f.wave), timer(f.wave, f.period)
                pair, key = (wave, e), keys(wave)
                used = tuple(sorted(set(key)))
                if pair not in number:
                    number[pair] = len(self.sources) + 1
                    levels = [used.index(v) for v in key]
                    if envelope:
                        levels = [v << 4 | shape for v, (r, shape) in zip(levels, wave)]
                    self.sources.append(dict(Target=TARGET + voice, Repeat=0, Rows=marked(levels)))
                    if used not in lists:
                        lists[used] = len(self.lists)
                        self.lists.append([])
                    self.pairs.append(dict(Effect=e, Source=number[pair], Voice=voice, Levels=len(used),
                                           List=lists[used]))
                one, away = self.map_of(known, lists[used], used, wave, f.depth)
                at = self.position(wave, away, f.period, f.depth)
                state = (number[pair], one, at)
                if f.begin or state != last:
                    column[30 + e][i] = one
                    column[34 + e][i] = 0x80 | at >> 8
                    column[38 + e][i] = at & 255
                periods = [self.tables[envelope].values[at + away[v]] for v in key]
                plays.append(periods)
                if f.begin or last is None or last[0] != number[pair]:
                    column[14 + 4 * e][i] = 0x80 | TARGET + voice
                    column[15 + 4 * e][i] = 0x80 | number[pair]
                    column[16 + 4 * e][i] = 0x80 | (0x60 if f.begin else 0)
                    if f.begin and not envelope:
                        column[2 * k][i] = periods[-1] & 255
                        column[2 * k + 1][i] = 0x80 | periods[-1] >> 8 | (0 if periods[-1] & 255 else 0x40)
                if getattr(f, "reset", False):  # the place alone
                    column[16 + 4 * e][i] |= 0xA0
                if column[16 + 4 * e][i] or pre is None or now[0] != pre[0] or now != pre and now[1] == 256:
                    column[16 + 4 * e][i] |= 0x80 | SELECT.index(now[0]) | (0x10 if now[1] == 256 else 0)
                    column[17 + 4 * e][i] = now[1] & 255
                elif now != pre:
                    column[17 + 4 * e][i] = now[1] & 255
                last, pre = state, now
            self.plays.append(plays)
        self.column = column

    def map_of(self, known, which, used, wave, depth):
        """The number of the map of a depth in the list of these levels, and its distance for each of them."""
        if (which, depth) not in known:
            away, table = {}, self.tables[is_envelope(wave)]
            if is_envelope(wave):
                near = [table.near(one) for one in self.bases]
                for v, x in zip(keys(wave), shares(wave, depth)):
                    one = round(-table.steps * math.log2(x / base(wave, 1)))
                    away[v] = max(-math.floor(min(near)), min(table.entries - 1 - math.ceil(max(near)), one))
            else:
                for v in used:
                    away[v] = round(table.steps * (v - 8) / 7 * depth / 96)
            order = [away[v] for v in reversed(used)]
            steps = [2 * order[0]] + [2 * (b - a) for a, b in zip(order, order[1:])]
            if steps not in self.maps:
                self.maps.append(steps)
            known[which, depth] = (len(self.lists[which]), away)
            self.lists[which].append(self.maps.index(steps))
        return known[which, depth]

    def position(self, wave, away, period, depth):
        """The position of the note with the smallest mean error over the rows."""
        want, key = [max(1.0, period * x) for x in shares(wave, depth)], keys(wave)
        table, best = self.tables[is_envelope(wave)], None
        near = table.near(base(wave, period))
        if not is_envelope(wave):       # level 8 is the note before the periods are moved together
            near -= table.steps * math.log2(sum(2 ** ((v - 8) / 7 * depth / 96) for v in wave) / len(wave))
        low, high = -min(away[v] for v in key), table.entries - 1 - max(away[v] for v in key)
        for at in (math.floor(near), math.floor(near) + 1):
            at = max(low, min(high, at))
            wrong = sum(abs(math.log2(max(1, table.values[at + away[v]]) / x)) for v, x in zip(key, want))
            if best is None or wrong < best[0]:
                best = (wrong, at)
        return best[1]

    def json(self):
        return json.dumps(dict(Rate=self.rate, Repeat=0, Effects=sum(1 << e for e in self.effects[:len(self.voices)]),
                               Columns=self.column, Sources=self.sources, Pairs=self.pairs, Lists=self.lists,
                               Maps=self.maps, Tables=[dict(Period=one.first, Entries=one.entries, Steps=one.steps)
                                                       for one in self.tables]))

    def file(self, folder):
        """The tune file. folder has the tools."""
        done = subprocess.run([os.path.join(folder, "ymxr-pitch")], input=self.json().encode(), capture_output=True)
        if done.returncode:
            raise RuntimeError(done.stderr.decode()[-900:])
        return done.stdout
