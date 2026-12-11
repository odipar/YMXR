# Pass 2 of decision 19, the rig: a start the model reads later.
T = '/private/tmp/claude-504/s/030295990810/scratchpad/s19/tree/68k/test/emu/test_ymxr.py'
s = open(T).read()
def rep(a, b):
    global s
    assert s.count(a) == 1, a[:70]
    s = s.replace(a, b)

rep('''    head of the frame after the tick, the pending byte clear and that frame
    in FX_PF (#473 stage 4; buffer.S, ymxr_mpf).
''', '''    head of the frame after the tick, the pending byte clear and that frame
    in FX_PF (#473 stage 4; buffer.S, ymxr_mpf).
    With the lookup the pass after a start records it, and the first read
    that sets later frames resolves it (#473, decision 19; buffer.S,
    ymxr_bres): the rig computes the start's following from the period
    and the source, and reads each resolve of a start against it.
''')
rep('''        self.fields = self.FIELDS + (("FX_PENDING", "FX_PF") if self.defers else ())
''', '''        # with decision 19 a start the model reads later (lazy)
        self.lazy = "ymxr_bstq" in symbols
        self.fields = self.FIELDS + (("FX_PENDING", "FX_PF") if self.defers else ()) \\
            + (("FX_XN", "FX_FSTART", "FX_COUNT") if self.lazy else ())
''')
rep('''        self.performs = [[] for _ in range(4)]  # the times of the frame's switches
''', '''        self.performs = [[] for _ in range(4)]  # the times of the frame's switches
        # the starts the model reads later, by (effect, s + 1): each
        # (frame, rows, T, halt, cut, shape) and each resolve's record
        self.later_starts, self.start_reads = {}, {}
        self.read_later = self.ended_unread = 0
        self.suspended = False
''')
rep('''        def access(mu, kind, address, size, value, e):
            if self.inside and self.first[-1][e] is None:
''', '''        def access(mu, kind, address, size, value, e):
            if self.inside and not self.suspended and self.first[-1][e] is None:
''')
rep('''        # each installer's first instruction: a switch (ticks.S, INSTALL)
''', '''        # the resolve of a start the model reads later, to the end of the
        # resolve (_resolve), its reads of the select left out of the
        # frame code's (#473, decision 19)
        if self.lazy:
            def suspend(mu, address, size, data):
                self.suspended = True
            m.mu.hook_add(UC_HOOK_CODE, suspend, begin=CODE + symbols["ymxr_bsts"],
                          end=CODE + symbols["ymxr_bsts"])
            for label in ("ymxr_bstq", "ymxr_bste"):
                m.mu.hook_add(UC_HOOK_CODE, self._start_read, user_data=label[-1],
                              begin=CODE + symbols[label], end=CODE + symbols[label])
        # each installer's first instruction: a switch (ticks.S, INSTALL)
''')
rep('''        self.resolves.setdefault(len(self.heads) - 1, []).append(
            (e, self.m.byte(r + at["FX_SELECT"])))
''', '''        self.resolves.setdefault(len(self.heads) - 1, []).append(
            (e, self.m.byte(r + at["FX_SELECT"])))
        self.suspended = False
''')
rep('''    def _halt(self, mu, address, size, e):
''', '''    def _start_read(self, mu, address, size, kind):
        # the end of a start's resolve, a3 the record: q where the model
        # follows the start, e where the start ends the following
        at = self.at
        r = mu.reg_read(UC_M68K_REG_A3)
        e = (r - BUFFERED_WS - at["WS_FX"]) // at["FX_SIZE"]
        record = {f: (self.m.long if f in self.LONGS + ("FX_PF", "FX_FSTART") else self.m.word
                      if f in self.WORDS else self.m.byte)(r + at[f]) for f in self.fields}
        self.start_reads[(e, record["FX_FSTART"])] = (kind, record)

    def _halt(self, mu, address, size, e):
''')
rep('''            records.append({f: (m.long if f in self.LONGS + ("FX_PF",) else m.word
''', '''            records.append({f: (m.long if f in self.LONGS + ("FX_PF", "FX_FSTART") else m.word
''')
rep('''            f, e, n, cut = self.pending.pop(0)
            R = self.tune.sources[n][1]
            record = self.heads[f + 1][e]
            T = record["FX_T"]
''', '''            f, e, n, cut = self.pending.pop(0)
            R = self.tune.sources[n][1]
            record = self.heads[f + 1][e]
            if self.lazy and record["FX_MARK"] == self.recuts and record["FX_XN"] == 0:
                wrong = self.start_later(f, e, n, cut, record, period)
                if wrong:
                    return wrong
                continue
            T = record["FX_T"]
''')
rep('''        while self.refollows and self.refollows[0][0] + 1 < len(self.heads):
            f, e = self.refollows.pop(0)
''', '''        for key in sorted(set(self.later_starts) & set(self.start_reads)):
            wrong = self.start_read(key)
            if wrong:
                return wrong
        while self.refollows and self.refollows[0][0] + 1 < len(self.heads):
            f, e = self.refollows.pop(0)
''')
rep('''    def refollow(self, f, e):
''', '''    PRESCALERS = (4, 10, 16, 50, 64, 100, 200)

    def start_later(self, f, e, n, cut, record, period):
        """A start in frame f the model reads later (#473, decision 19):
        its following as follow computes it, T the timer's period where the
        rig fires the ticks and otherwise the prescaler times the count in
        the record, kept for the resolve's record (start_read). A failure's
        text, or None."""
        select, count = record["FX_SELECT"] & 7, record["FX_COUNT"] or 256
        T = period[e] if period is not None else \\
            self.PRESCALERS[select - 1] * count if select else 0
        rows = self.stop_row(n, record["FX_SHAPE"], cut)
        first = f * self.L + T * 65536
        last = first + rows * T * 65536
        halt = last // self.L + 1
        if self.last[e] == f:
            self.follows[e] = (rows + 1, T * 65536, first, last)
            self.running[e] = cut
            self.shape[e] = record["FX_SHAPE"]
            self.place[e] = self.tune.cuts[cut - 1][0] if cut and \\
                4 <= record["FX_SHAPE"] <= 10 else 0
        for key in sorted(k for k in self.later_starts if k[0] == e):
            if key in self.start_reads:
                wrong = self.start_read(key)
                if wrong:
                    return wrong
            else:
                del self.later_starts[key]      # this start ends it unread
                self.ended_unread += 1
        self.later_starts[(e, f + 1)] = (f, rows, T, halt, cut, record["FX_SHAPE"])
        self.followed += 1
        self.read_later += 1
        return None

    def start_read(self, key):
        """The resolve of a start the model reads later against its
        following (later): the period, the row that stops the timer where
        WS_EARLY is set, and the halt; a resolve that ends the following
        halts in the frame after the start. A failure's text, or None."""
        f, rows, T, halt, cut, shape = self.later_starts.pop(key)
        kind, record = self.start_reads.pop(key)
        e = key[0]
        if self.loose[e] and self.last[e] == f:
            return None                 # a row changed the timer, pass 3b
        if kind == "e":
            if record["FX_MARK"] or T and halt != f + 1:
                return "frame %d, effect %d: a resolve that ends the following, the mark" \\
                       " %02X, and for row %d and T %d the halt in frame %d" % (
                           f, e, record["FX_MARK"], rows, T, halt)
            return None
        if record["FX_T"] != T:
            return "frame %d, effect %d: the resolve's period %d, and the timer's %d" % (
                f, e, record["FX_T"], T)
        if self.early and not (cut and 4 <= shape <= 10) and record["FX_FSTOP"] != rows:
            return "frame %d, effect %d: the resolve's row %d, and the source's %d" % (
                f, e, record["FX_FSTOP"], rows)
        if record["FX_FHALT"] != halt or record["FX_FROM"] != record["FX_FIRST"]:
            return "frame %d, effect %d: the resolve's halt in frame %d, and for row %d and T" \\
                   " %d the halt in frame %d" % (f, e, record["FX_FHALT"], rows, T, halt)
        return None

    def refollow(self, f, e):
''')
rep('''        d = [sum(one.deferred for one in models), sum(one.performed for one in models)]
        later = "" if not d[0] else (
            "; %d deferred starts, %d switches in the model's frame" % tuple(d) if ticked
            else "; %d deferred starts" % d[0])
''', '''        d = [sum(one.deferred for one in models), sum(one.performed for one in models)]
        later = "" if not d[0] else (
            "; %d deferred starts, %d switches in the model's frame" % tuple(d) if ticked
            else "; %d deferred starts" % d[0])
        r = [sum(one.read_later for one in models), sum(one.ended_unread for one in models)]
        if r[0]:
            later += "; the model reads %d of the starts at a later read (#473, decision" \\
                " 19), and %d of them end unread" % tuple(r)
''')
open(T, 'w').write(s)
print('pass 2, rig: applied')
