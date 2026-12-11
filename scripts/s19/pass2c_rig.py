"""Pass 2, the rig: -advance stops the plain core's timer at the halt of a
start the model reads later. TREE the tree, the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
p = TREE + '/68k/test/emu/test_ymxr.py'
s = open(p).read()

def sub(old, new):
    global s
    assert s.count(old) == 1, old
    s = s.replace(old, new)

sub('''        # the switch in frame at, through a spare vector, and a timer the
        # model has stopped, which a tick stops, is stopped in the plain
        # core's register too.
        if not model.defers or not 0 < at < len(model.heads):
            return
        for e in range(4):''', '''        # the switch in frame at, through a spare vector, and a timer the
        # model has stopped, which a tick stops, is stopped in the plain
        # core's register too. A start the model reads later (#473,
        # decision 19) stops at the halt the rig computes for it
        # (TickModel.select), after the followings of the frames before.
        if not model.defers or not 0 < at < len(model.heads):
            return
        wrote = model.follow()
        assert wrote is None, "%s %s" % (name, wrote)
        for e in range(4):''')
sub('''            if tune.effects >> e & 1 and not now["FX_SELECT"] & 7:
                ctrl, shift = TIMER[e]["ctrl"], TIMER[e]["shift"]''',
    '''            if tune.effects >> e & 1 and not model.select(at, e) & 7:
                ctrl, shift = TIMER[e]["ctrl"], TIMER[e]["shift"]''')
sub('''        self.later_starts, self.start_reads = {}, {}
''', '''        self.later_starts, self.start_reads = {}, {}
        self.start_halts = {}           # the halt of each, by the same key
''')
sub('''        self.later_starts[(e, f + 1)] = (f, rows, T, halt, cut, record["FX_SHAPE"])
''', '''        self.later_starts[(e, f + 1)] = (f, rows, T, halt, cut, record["FX_SHAPE"])
        self.start_halts[(e, f + 1)] = halt
''')
sub('''    def start_read(self, key):''', '''    def select(self, f, e):
        """Effect e's select in the head of frame f; of a start the model
        reads later (#473, decision 19), 0 from the halt start_later
        computes. The head's FX_FHALT and FX_FSTART are WS_LEFT and WS_NEXT
        at the start, frame s, the key's s + 1 (buffer.S, ymxr_bsts)."""
        record = self.heads[f][e]
        if self.lazy and record["FX_MARK"] == self.recuts and record["FX_XN"] == 0xFF:
            s = ((record["FX_FHALT"] | 0xFF000000) + record["FX_FSTART"]) & 0xFFFFFFFF
            halt = self.start_halts.get((e, s + 1))
            if halt is not None and f >= halt:
                return 0
        return record["FX_SELECT"]

    def start_read(self, key):''')
open(p, 'w').write(s)
