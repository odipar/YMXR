"""The plain player's timers, frame by frame and tick by tick, as the rig's
-ticked run has them: the MFP writes of the frame procedure (SPEC.md 4)
and of the ticks (5.1), into the rig's Timers (test_ymxr.py)."""

PRESCALER = [0, 4, 10, 16, 50, 64, 100, 200]
MFP_CLOCK = 2457600
EFFECT = 14
SYNC_TARGET = 25
# the column of the marker of each target (SPEC.md 2.1)
MARKER = {n: 0 for n in range(14)}
MARKER.update({14: 1, 15: 1, 16: 1, 17: 1, 18: 1, 19: 1, 20: 1, 21: 2,
               22: 0, 23: 0, 24: 0, 25: 1, 26: 1, 27: 1})


class Timers:
    """The rig's Timers, one effect a timer, the writes given as
    (effect, 'ctrl'|'data', value): the control field's value is the
    timer's four bits."""

    def __init__(self):
        self.mode = [0] * 4
        self.count = [256] * 4
        self.pending = [None] * 4
        self.phase = [float(PRESCALER[0] * 256)] * 4
        self.now = 0.0
        self.left = [None] * 4
        self.restarts = [0] * 4

    def write(self, i, reg, value):
        if reg == 'ctrl':
            mode = value
            was = self.mode[i]
            if was and not mode:
                self.left[i] = self.counter(i)
            if mode and was and mode != was:
                self.phase[i] = self.now + (self.phase[i] - self.now) \
                    * PRESCALER[mode & 7] / PRESCALER[was & 7]
            self.mode[i] = mode
            if mode and not was:
                self.restarts[i] += 1
                left = self.left[i] if self.left[i] is not None else self.count[i]
                self.phase[i] = self.now + PRESCALER[mode & 7] * left
                self.left[i] = None
        else:
            if self.mode[i] == 0:
                self.count[i] = value or 256
                self.pending[i] = None
                self.left[i] = None
            else:
                self.pending[i] = value or 256

    def counter(self, i):
        if self.mode[i]:
            prescaler = PRESCALER[self.mode[i] & 7]
            return max(1, int(-(-(self.phase[i] - self.now) // prescaler)))
        return self.left[i] if self.left[i] is not None else self.count[i]

    def period(self, i):
        return PRESCALER[self.mode[i] & 7] * self.count[i]


class Plain:
    """The plain player of a tune (the rig's Tune): step() plays one frame,
    its play call and its ticks; mode[e] before each play call is the
    timer's state the rig reads."""

    def __init__(self, tune, L):
        self.tune = tune
        self.L = L                      # 1/65,536 of a cycle
        self.clocks = L / 65536.0
        self.timers = Timers()
        self.row = 0
        self.ended = False
        self.fx = [dict(target=0, using=0, source=0, connected=False, place=0, cut=0,
                        crun=0, pending=None, count=0, select=0) for _ in range(4)]
        # the claim list: the effects whose timers the tune has
        if tune.claim_list is not None:
            init, entries = tune.claim_list
            explicit = 0
            for _, i, _ in entries:
                explicit |= 1 << i
            self.own = init | (tune.effects & 0x0F & ~explicit)
        else:
            self.own = tune.effects & 0x0F
        self.ticks = [0] * 4
        self.switches = []      # the effects whose pending start a tick
                                # performed in the last frame

    def claimed(self, i):
        return bool(self.own & 1 << i)

    def live(self, i):
        return bool(self.tune.effects & 1 << i) and self.claimed(i) and self.timers.mode[i] != 0

    def counting(self, i):
        """Whether the timer counts as a frame reads it: its select, 0 where
        the host has the timer (the select mask)."""
        return self.claimed(i) and self.timers.mode[i] & 7 != 0

    def stop(self, i):
        self.timers.write(i, 'ctrl', 0)
        self.timers.pending[i] = self.timers.pending[i]

    def rows_of(self, crun, R):
        return (0, R - 1) if crun == 0 else self.tune.cuts[crun - 1]

    def source(self, s):
        return self.tune.sources[s]

    def step_effect(self, i, r):
        tune, fx, tm = self.tune, self.fx[i], self.timers
        t = EFFECT + 4 * i
        T, S, K, N = r[t], r[t + 1], r[t + 2], r[t + 3]
        X = r[tune.cut_at + i] if tune.cut_at is not None else 0
        counting = self.counting(i)     # before the row's reset
        if K & 0x80 and K & 0x40 and not K & 0x08:
            self.stop(i)
        if T & 0x80:
            fx['target'] = T & 0x7F
        if X & 0x80 and (not S & 0x80 or S & 0x7F):
            fx['cut'] = X & 0x7F
        if S & 0x80:
            s = S & 0x7F
            if s == 0:
                fx['pending'] = None
                self.stop(i)
            elif K & 0x80 and K & 0x08 and fx['connected'] and self.counting(i):
                count = N if N or K & 0x10 else fx['count']
                fx['count'] = count
                fx['pending'] = dict(source=s, using=fx['target'], reset=bool(K & 0x20),
                                     timer=bool(K & 0x40), select=K & 7, count=count,
                                     cut=fx['cut'])
                return
            else:
                fx['pending'] = None
                R = self.source(s)[1]
                fx['crun'] = fx['cut']
                F, L = self.rows_of(fx['crun'], R)
                if K & 0x80 and K & 0x20:
                    fx['place'] = F
                else:
                    fx['place'] = fx['place'] % R
                    if not F <= fx['place'] <= L:
                        fx['place'] = F
                fx['source'] = s
                fx['using'] = fx['target']
                fx['connected'] = True
        elif X & 0x80 and counting and fx['connected'] and fx['source']:
            fx['crun'] = fx['cut']
            F, L = self.rows_of(fx['crun'], self.source(fx['source'])[1])
            if not F <= fx['place'] <= L:
                fx['place'] = F
        if K & 0x80:
            if K & 0x40:
                c = N if N or K & 0x10 else fx['count']
                tm.write(i, 'data', c)
                fx['count'] = c
            elif N or K & 0x10:
                tm.write(i, 'data', N)
                fx['count'] = N
            tm.write(i, 'ctrl', K & 7)
            fx['select'] = K & 7
            if K & 0x20 and (not S & 0x80 or S == 0x80) and fx['connected'] and fx['source']:
                fx['place'] = self.rows_of(fx['crun'], self.source(fx['source'])[1])[0]
        elif N:
            tm.write(i, 'data', N)
            fx['count'] = N

    def tick(self, i):
        tune, fx, tm = self.tune, self.fx[i], self.timers
        self.ticks[i] += 1
        if not fx['connected']:
            self.stop(i)
            return
        s = fx['source']
        at, R, RR, columns = self.source(s)
        F, L = self.rows_of(fx['crun'], R)
        copying = tune.copy is not None and s == tune.copy
        if fx['crun'] or tune.counted[s] or copying:
            last = fx['place'] == L
        else:
            last = bool(columns[MARKER[fx['using']]][fx['place']] & 0x80)
        if not last:
            fx['place'] += 1
            return
        p = fx['pending']
        if p:
            switch = [i, self.timers.now, None]
            self.switches.append(switch)
            if p['timer']:
                self.stop(i)
            tm.write(i, 'data', p['count'])
            tm.write(i, 'ctrl', p['select'])
            R2 = self.source(p['source'])[1]
            F2, L2 = self.rows_of(p['cut'], R2)
            place = F2 if p['reset'] else (L + 1) % R2
            fx.update(source=p['source'], using=p['using'],
                      place=place if F2 <= place <= L2 else F2, crun=p['cut'],
                      pending=None)
            switch[2] = fx['place']
            return
        if RR < R:
            fx['place'] = RR if F <= RR <= L else F
            return
        self.stop(i)

    def claims(self, rowno):
        if self.tune.claim_list is None:
            return
        for row, i, restore in self.tune.claim_list[1]:
            if row != rowno:
                continue
            if restore:
                self.stop(i)
                self.fx[i]['pending'] = None
                self.own &= ~(1 << i)
            else:
                self.stop(i)
                self.own |= 1 << i

    def frame(self):
        """One frame: the play call's writes at its start, then the ticks
        due before the next play call."""
        tune, tm = self.tune, self.timers
        self.switches = []
        if not self.ended:
            rowno = self.row
            r = tune.rows[rowno]
            tm.now = 0.0
            for i in range(4):
                if tune.effects & 1 << i:
                    self.step_effect(i, r)
            self.claims(rowno)
            self.row += 1
            if self.row == tune.R:
                if tune.RR == tune.R:
                    self.ended = True
                self.row = tune.RR
        clocks = self.clocks
        while True:
            soonest = None
            for i in range(4):
                if self.live(i) and tm.phase[i] < clocks:
                    if soonest is None or tm.phase[i] < tm.phase[soonest]:
                        soonest = i
            if soonest is None:
                break
            i = soonest
            if tm.pending[i] is not None:
                tm.count[i] = tm.pending[i]
                tm.pending[i] = None
            tm.now = tm.phase[i]
            tm.phase[i] += tm.period(i)
            self.tick(i)
            tm.now = 0.0
        for i in range(4):
            if tm.mode[i] and self.claimed(i):
                tm.phase[i] -= clocks

    def after(self, i):
        """Effect i's timer after the last frame's ticks: None where it is
        stopped, else (phase, place, period), phase the cycles from the
        next play call to the next tick, place the row that tick reads and
        period the cycles from one tick to the next from there on."""
        tm, fx = self.timers, self.fx[i]
        if not tm.mode[i]:
            return None
        count = tm.pending[i] if tm.pending[i] is not None else tm.count[i]
        return tm.phase[i], fx['place'], PRESCALER[tm.mode[i] & 7] * count
