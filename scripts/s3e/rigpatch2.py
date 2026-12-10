import os
p = os.path.expanduser('~/git/YMXR-473/68k/test/emu/test_ymxr.py')
s = open(p).read()
a = s.index("class TickModel:")
b = s.index("def ticked_runs(names):")
t = s[a:b]


def rep(old, new, count=1):
    global t
    n = t.count(old)
    assert n == count, (old[:80], n)
    t = t.replace(old, new)


rep('''    prepares its key: each effect's select, and where the model follows a
    source that plays once, its period T, its first tick and the tick that
    reads its last row and stops the timer, in MFP cycles from frame 0's
    play call and 1/256 of a cycle.''', '''    prepares its key: each effect's select, and where the model follows a
    source that plays once, its period T, its first tick and the tick that
    reads its last row and stops the timer, in MFP cycles from frame 0's
    play call and 1/65,536 of a cycle.''')
rep('''    that changes the timer of such a source without a start."""''',
    '''    that changes the timer of such a source without a start. A scheduled
    effect (FX_TRK $80, the timer schedule of #473 3e) is checked at every
    frame by its select alone. And each read of a select by the frame code
    before the frame writes it finds the timer's state, 0 where it is
    stopped, in every effect whose checks run."""''')
rep('''    WORDS = ("FX_T", "FX_P", "FX_R", "FX_RR")''', '''    WORDS = ("FX_T", "FX_P", "FX_R", "FX_RR", "FX_TF")''')
rep('''        self.track = [bool(m.byte(BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                                  + self.at["FX_TRK"])) for e in range(4)]''',
    '''        paths = [m.byte(BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                        + self.at["FX_TRK"]) for e in range(4)]
        self.track = [path == 1 for path in paths]
        self.sched = [path == 0x80 for path in paths]
        self.scheds = sum(self.sched)
        self.sselects = self.shalted = self.reads = 0
        # the first access of the frame code to each select, by serial:
        # None, or "w", or the select a read finds
        self.first, self.inside = [], False
        select = [BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                  + self.at["FX_SELECT"] for e in range(4)]

        def left(mu, address, size, data):
            self.inside = False

        def access(mu, kind, address, size, value, e):
            if self.inside and self.first[-1][e] is None:
                self.first[-1][e] = "w" if kind == UC_MEM_WRITE else m.byte(address)
        m.mu.hook_add(UC_HOOK_CODE, left, begin=CODE + symbols["ymxr_bread"],
                      end=CODE + symbols["ymxr_bread"])
        for e, at in enumerate(select):
            m.mu.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, access, user_data=e,
                          begin=at, end=at)''')
rep('''        self.heads.append(records)
        self.L = m.long(BUFFERED_WS + at["WS_L"]) * 256 + m.byte(BUFFERED_WS + at["WS_LF"])''',
    '''        self.heads.append(records)
        self.first.append([None] * 4)
        self.inside = True
        self.L = m.long(BUFFERED_WS + at["WS_L"]) * 65536 + m.word(BUFFERED_WS + at["WS_LF"])''')
rep('''        for e in range(4):
            if not tune.effects & 1 << e:
                continue
            c = EFFECT + 4 * e
            src, ctl, count = row[c + 1], row[c + 2], row[c + 3]''', '''        for e in range(4):
            if not tune.effects & 1 << e or self.sched[e]:
                continue
            c = EFFECT + 4 * e
            src, ctl, count = row[c + 1], row[c + 2], row[c + 3]''')
rep('''            self.selects += 1
            select, record = head[e]["FX_SELECT"] & 7, head[e]
            if self.lazy and self.track[e] and record["FX_ST"] == 1 \\
                    and record["FX_R"] == record["FX_RR"] \\
                    and record["FX_END"] * 256 + record["FX_TF"] < f * self.L:
                select = 0
            if bool(select) != bool(timers.mode[e]):
                return "frame %d, effect %d: the model's select %d, and the timer's %d" % (
                    f, e, select, timers.mode[e])
        return None''', '''            self.selects += 1
            self.sselects += self.sched[e]
            select, record = head[e]["FX_SELECT"] & 7, head[e]
            read = self.first[f][e] if f < len(self.first) else None
            if read not in (None, "w"):
                self.reads += 1
                if bool(read & 7) != bool(timers.mode[e]):
                    return "frame %d, effect %d: the frame code reads the select %d, and the" \\
                        " timer's is %d" % (f, e, read & 7, timers.mode[e])
            if self.lazy and self.track[e] and record["FX_ST"] == 1 \\
                    and record["FX_R"] == record["FX_RR"] \\
                    and record["FX_END"] * 65536 + record["FX_TF"] < f * self.L:
                select = 0
            if bool(select) != bool(timers.mode[e]):
                return "frame %d, effect %d: the model's select %d, and the timer's %d" % (
                    f, e, select, timers.mode[e])
        return None''')
rep('''            first = record["FX_TICK"] * 256 + record["FX_TF"]
            last = record["FX_END"] * 256 + record["FX_TF"]''', '''            first = record["FX_TICK"] * 65536 + record["FX_TF"]
            last = record["FX_END"] * 65536 + record["FX_TF"]''')
rep('''            rows = (last - first) // (T * 256) if T else -1
            if first != (f * self.L + T * 256) % (1 << 40) or not 0 <= rows < R \\
                    or last != first + rows * T * 256 or record["FX_FROM"] != record["FX_FIRST"]:
                return "frame %d, effect %d: the model's first tick %r and last %r for R %d" \\
                       " and T %d from %r" % (f, e, first / 256.0, last / 256.0, R, T,
                                              f * self.L / 256.0)
            if self.last[e] == f:
                self.follows[e] = (rows + 1, T * 256, first, last)''', '''            rows = (last - first) // (T * 65536) if T else -1
            if first != (f * self.L + T * 65536) % (1 << 48) or not 0 <= rows < R \\
                    or last != first + rows * T * 65536 or record["FX_FROM"] != record["FX_FIRST"]:
                return "frame %d, effect %d: the model's first tick %r and last %r for R %d" \\
                       " and T %d from %r" % (f, e, first / 65536.0, last / 65536.0, R, T,
                                              f * self.L / 65536.0)
            if self.last[e] == f:
                self.follows[e] = (rows + 1, T * 65536, first, last)''')
rep('''        model's. A failure's text, or None. A frame of a length with a
        remainder past 1/256 of a cycle is L in 1/256 of a cycle rounded
        down (ymxr_minit), so a halt the model times from a play call
        frames before is that many remainders before the timer's."""
        begin, end = f * self.L, (f + 1) * self.L
        exact = MFP_CLOCK * 256.0 / self.tune.rate
        slack = 0 if exact == self.L else int(-(-f * (exact - self.L) // 1)) + 1
''', '''        model's. A failure's text, or None. The rig places the play calls L
        apart, L as the header defines it (#473, decision 11), and a halt
        is the model's to 1/65,536 of a cycle, the rounding of a rescale."""
        begin, end = f * self.L, (f + 1) * self.L
        slack = 1
''')
rep('''            halts, self.halts[e] = self.halts[e], []
            if self.tune.effects & 1 << e and self.track[e]:''', '''            halts, self.halts[e] = self.halts[e], []
            if self.sched[e]:
                self.shalted += len(halts)
                continue
            if self.tune.effects & 1 << e and self.track[e]:''')
rep('''                stops = [begin + int(round(now * 256)) for now in halts]
                if not same(stops, last):
                    return "frame %d, effect %d: the timer stopped at %r, and the model's" \\
                           " halt from row to row at %r" % (
                               f, e, [x / 256.0 for x in stops], [x / 256.0 for x in last])''',
    '''                stops = [begin + int(round(now * 65536)) for now in halts]
                if not same(stops, last):
                    return "frame %d, effect %d: the timer stopped at %r, and the model's" \\
                           " halt from row to row at %r" % (
                               f, e, [x / 65536.0 for x in stops], [x / 65536.0 for x in last])''')
rep('''            stops = [begin + int(round(now * 256)) for now in halts]
            if not same(stops, [last] if begin <= last < end else []):
                return "frame %d, effect %d: the timer stopped at %r, and the model's last" \\
                       " tick is %r" % (f, e, [x / 256.0 for x in stops], last / 256.0)''',
    '''            stops = [begin + int(round(now * 65536)) for now in halts]
            if not same(stops, [last] if begin <= last < end else []):
                return "frame %d, effect %d: the timer stopped at %r, and the model's last" \\
                       " tick is %r" % (f, e, [x / 65536.0 for x in stops], last / 65536.0)''')
rep('''        """The ticks of a tracked effect's record in [begin, end), in 1/256
        of a cycle,''', '''        """The ticks of a tracked effect's record in [begin, end), in
        1/65,536 of a cycle,''')
rep('''        T = record["FX_T"] * 256
        first = record["FX_TICK"] * 256 + record["FX_TF"]''', '''        T = record["FX_T"] * 65536
        first = record["FX_TICK"] * 65536 + record["FX_TF"]''')
rep('''            last = record["FX_END"] * 256 + record["FX_TF"]''',
    '''            last = record["FX_END"] * 65536 + record["FX_TF"]''')
rep('''        t = [sum(getattr(one, k) for one in models)
             for k in ("tracks", "tgaps", "trows", "tcounted", "thalted")]''',
    '''        t = [sum(getattr(one, k) for one in models)
             for k in ("tracks", "tgaps", "trows", "tcounted", "thalted")]
        u = [sum(getattr(one, k) for one in models)
             for k in ("scheds", "sselects", "shalted", "reads")]''')
rep('''                " and %d rows that change the timer without a start, %d of their ticks and"
                " %d halts; and %d starts of the gap and %d rows that change such a timer"
                " without a start are left to pass 3b" % tuple(n[:4] + t + n[4:]))''',
    '''                " and %d rows that change the timer without a start, %d of their ticks and"
                " %d halts; and %d starts of the gap and %d rows that change such a timer"
                " without a start are left to pass 3b; a timer schedule for %d effects, %d"
                " selects and %d halts; %d reads of a select by the frame code" % tuple(
                    n[:4] + t + n[4:] + u))''')
s = s[:a] + t + s[b:]
open(p, 'w').write(s)
print("patched")
