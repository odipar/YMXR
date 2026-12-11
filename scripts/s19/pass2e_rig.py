"""Pass 2, the rig: the list of a start's recuts (#473, decision 19).
TREE the tree, the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
p = TREE + '/68k/test/emu/test_ymxr.py'
s = open(p).read()


def sub(old, new):
    global s
    assert s.count(old) == 1, old
    s = s.replace(old, new)


sub('''    With the lookup the first read that sets later frames follows a start
    (#473, decision 19; buffer.S, ymxr_bres): the rig computes the start's
    following from the period and the source, and reads each resolve of a
    start against it.
''', '''    With the lookup the first read that sets later frames follows a start
    (#473, decision 19; buffer.S, ymxr_bres): the rig computes the start's
    following from the period and the source, and reads each resolve of a
    start against it. A recut can list the recuts of such a start
    (ymxr_bxsel), whose resolve the rig reads as a resolve of recuts.
''')
sub('''            m.mu.hook_add(UC_HOOK_CODE, suspend, begin=CODE + symbols["ymxr_bsts"],
                          end=CODE + symbols["ymxr_bsts"])
            for label in ("ymxr_bstq", "ymxr_bste"):''', '''            for label in ("ymxr_bsts", "ymxr_bstl"):
                m.mu.hook_add(UC_HOOK_CODE, suspend, begin=CODE + symbols[label],
                              end=CODE + symbols[label])
            for label in ("ymxr_bstq", "ymxr_bste", "ymxr_bstl"):''')
sub('''        # the end of a start's resolve, a3 the record: q where the model
        # follows the start, e where the start ends the following
''', '''        # the end of a start's resolve, a3 the record: q where the model
        # follows the start, e where the start ends the following, and l
        # where the record lists the start's recuts, before T
''')
sub('''        if kind == "e":''', '''        if kind == "l":
            return None                 # read as a resolve of recuts
        if kind == "e":''')
sub('''        reads later (#473, decision 19), 0 from the halt start_later
        computes. The head's FX_FHALT and FX_FSTART are WS_LEFT and WS_NEXT
        at the start, frame s, the key's s + 1 (buffer.S, ymxr_bsts)."""
        record = self.heads[f][e]
        if self.lazy and record["FX_MARK"] == self.recuts and record["FX_XN"] == 0xFF:
            s = ((record["FX_FHALT"] | 0xFF000000) + record["FX_FSTART"]) & 0xFFFFFFFF
            halt = self.start_halts.get((e, s + 1))''', '''        reads later (#473, decision 19), 0 from the halt start_later
        computes, which a recut moves (refollow). The head's FX_FHALT and
        FX_FSTART are WS_LEFT and WS_NEXT at the start, frame s, the key's s
        + 1 (buffer.S, ymxr_bsts), and where the record lists recuts
        FX_FSTART is s + 1 (ymxr_bxsel)."""
        record = self.heads[f][e]
        if self.lazy and record["FX_MARK"] == self.recuts:
            s = ((record["FX_FHALT"] | 0xFF000000) + record["FX_FSTART"]) & 0xFFFFFFFF
            key = (e, s + 1) if record["FX_XN"] == 0xFF else (e, record["FX_FSTART"])
            halt = self.start_halts.get(key)''')
sub('''        self.follows[e] = (J, T, first, last)
        self.refollows.append((f, e))''', '''        self.follows[e] = (J, T, first, last)
        self.refollows.append((f, e))
        if (e, self.last[e] + 1) in self.start_halts:
            self.start_halts[(e, self.last[e] + 1)] = last // self.L + 1''')
open(p, 'w').write(s)
