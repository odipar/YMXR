"""pitch.py - a writer for tunes with a pitch block (a proposal, SPEC.md 8.4).

A voice is a list of frames. Each frame has a table of levels, the period of the note, the depth, and whether a note
begins there. Level v of 0 to 15 plays at 2^((v - 8) / 7 * depth / 96) times the frequency of the note, and all periods
of a cycle are moved together, so that their mean frequency is that of the note.

The writer makes the maps and the positions, and ymxr-pitch packs them. The positions are chosen for the smallest mean
error, with the table of periods that the player makes (68k/player/pitch.S).
"""
import json, math, os, subprocess

STEPS = 1024                    # the steps of an octave in the table of periods
SELECT = [0, 4, 10, 16, 50, 64, 100, 200]
EFFECTS = 4
TARGET = 28                     # the pitch target of voice A


def period_table(first, entries):
    """The table of periods as the player makes it: first is 16.16 fixed point."""
    out, ratio = [0] * entries, round((1 - 2 ** (-8 / STEPS)) * 2 ** 22)
    for k in range(min(STEPS, entries)):
        if k % 8 == 0:
            slope = ((first >> 16) * ratio + ((first & 0xFFFF) * ratio >> 16)) >> 9
        at = first
        for n in range(k, entries, STEPS):
            out[n] = (at + 0x8000) >> 16
            at >>= 1
        first -= slope
    return out


def ratios(levels, depth):
    return [2 ** ((v - 8) / 7 * depth / 96) for v in levels]


class Tune:
    """The columns, the sources and the pitch block for these voices. timer(levels, period) returns the prescaler and
    the count. effects has the effect of each voice, 0 to 3 for timers A, D, B and C."""

    def __init__(self, voices, timer, effects=(0, 1, 2), volume=12, rate=50):
        rows = len(voices[0])
        column = [[0] * rows for _ in range(30 + 12)]
        self.sources, self.pairs, self.lists, self.maps = [], [], [], []
        self.voices, self.effects, self.rows, self.rate = voices, effects, rows, rate
        number, lists, known = {}, {}, {}
        # the table of periods: from the longest period of any frame to the shortest
        longest, shortest = 1.0, 4095.0
        for frames in voices:
            for wave, period, depth in {(tuple(f.wave), f.period, f.depth) for f in frames}:
                r = ratios(wave, depth); mean = sum(r) / len(r)
                longest, shortest = max(longest, period * mean / min(r)), min(shortest, period * mean / max(r))
        longest = min(longest, 4095.0)
        self.first = round(longest * 65536)
        self.entries = round(STEPS * math.log2(longest / max(shortest, 1.0))) + 2
        self.table = period_table(self.first, self.entries)
        column[7][0] = 0x80 | 56
        self.plays = []                 # for each voice and frame the periods of the rows
        for k, (frames, e) in enumerate(zip(voices, effects)):
            column[8 + k][0] = 0x80 | volume
            last = pre = None
            plays = []
            for i, f in enumerate(frames):
                wave, now = tuple(f.wave), timer(f.wave, f.period)
                pair = (wave, e)
                used = tuple(sorted(set(wave)))
                if pair not in number:
                    number[pair] = len(self.sources) + 1
                    self.sources.append(dict(Target=TARGET + k, Repeat=0, Rows=[used.index(v) for v in wave]))
                    if used not in lists:
                        lists[used] = len(self.lists); self.lists.append([])
                    self.pairs.append(dict(Effect=e, Source=number[pair], Voice=k, Levels=len(used), List=lists[used]))
                one, away = self.map_of(known, lists[used], used, f.depth)
                at = self.position(wave, used, away, f.period, f.depth)
                state = (number[pair], one, at)
                if f.begin or state != last:
                    column[30 + e][i] = one
                    column[34 + e][i] = 0x80 | at >> 8
                    column[38 + e][i] = at & 255
                periods = [self.table[max(0, at + away[used.index(v)])] for v in wave]
                plays.append(periods)
                if f.begin or last is None or last[0] != number[pair]:
                    column[14 + 4 * e][i] = 0x80 | TARGET + k
                    column[15 + 4 * e][i] = 0x80 | number[pair]
                    column[16 + 4 * e][i] = 0x80 | (0x60 if f.begin else 0)
                    if f.begin:
                        column[2 * k][i] = periods[-1] & 255
                        column[2 * k + 1][i] = 0x80 | periods[-1] >> 8 | (0 if periods[-1] & 255 else 0x40)
                if f.begin or now != pre:
                    if f.begin or now[0] != pre[0] or now[1] == 256 or column[16 + 4 * e][i]:
                        column[16 + 4 * e][i] |= 0x80 | SELECT.index(now[0]) | (0x10 if now[1] == 256 else 0)
                    column[17 + 4 * e][i] = now[1] & 255
                elif column[16 + 4 * e][i]:
                    column[16 + 4 * e][i] |= SELECT.index(now[0]) | (0x10 if now[1] == 256 else 0)
                    column[17 + 4 * e][i] = now[1] & 255
                last, pre = state, now
            self.plays.append(plays)
        self.column = column

    def map_of(self, known, which, used, depth):
        """The number of the map of a depth in the list of these levels, and its distances for each level."""
        if (which, depth) not in known:
            away = [round(STEPS * (v - 8) / 7 * depth / 96) for v in used]
            steps = [2 * away[-1]] + [2 * (a - b) for a, b in zip(away[-2::-1], away[:0:-1])]
            if steps not in self.maps:
                self.maps.append(steps)
            known[which, depth] = (len(self.lists[which]), away)
            self.lists[which].append(self.maps.index(steps))
        return known[which, depth]

    def position(self, wave, used, away, period, depth):
        """The position of the note with the smallest mean error over the rows."""
        r = ratios(wave, depth); mean = sum(r) / len(r)
        near = STEPS * math.log2(self.first / 65536 / (period * mean))
        best = None
        for at in (math.floor(near), math.floor(near) + 1):
            if at + min(away) < 0 or at + max(away) >= self.entries:
                continue
            wrong = sum(abs(math.log2(max(1, self.table[at + away[used.index(v)]]) * x / (period * mean)))
                        for v, x in zip(wave, r))
            if best is None or wrong < best[0]:
                best = (wrong, at)
        return best[1] if best else max(-min(away), min(self.entries - 1 - max(away), round(near)))

    def json(self):
        return json.dumps(dict(Rate=self.rate, Repeat=0, Effects=sum(1 << e for e in self.effects[:len(self.voices)]),
                               Columns=self.column, Sources=self.sources, Period=self.first, Entries=self.entries, Steps=STEPS,
                               Pairs=self.pairs, Lists=self.lists, Maps=self.maps))

    def file(self, folder):
        """The tune file. folder has the tools."""
        done = subprocess.run([os.path.join(folder, "ymxr-pitch")], input=self.json().encode(), capture_output=True)
        if done.returncode:
            raise RuntimeError(done.stderr.decode()[-900:])
        return done.stdout
