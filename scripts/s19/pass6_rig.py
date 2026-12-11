"""Pass 6: the rig fails a read of a select by the frame code in a record
that lists recuts or a start the model has not read (#473, decision 19).
TREE the tree, the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
P = TREE + '/68k/test/emu/test_ymxr.py'
s = open(P).read()


def sub(old, new):
    global s
    assert s.count(old) == 1, old
    s = s.replace(old, new)


sub('''    Each read of a select by the frame code before the frame writes it, in
    every effect whose timer is claimed, is against the timer's state, 0
    where it is stopped: a read of another state is the warning of the
    tools (#473, decision 17), reported and not a failure."""
''', '''    Each read of a select by the frame code before the frame writes it, in
    every effect whose timer is claimed, is against the timer's state, 0
    where it is stopped: a read of another state is the warning of the
    tools (#473, decision 17), reported and not a failure. A read of a
    select by the frame code outside a resolve, in a record that lists
    recuts or a start the model has not read, fails."""
''')

sub('''        self.first, self.inside = [], False
        select = [BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                  + self.at["FX_SELECT"] for e in range(4)]

        def left(mu, address, size, data):
            self.inside = False

        def access(mu, kind, address, size, value, e):
            if self.inside and not self.suspended and self.first[-1][e] is None:
                self.first[-1][e] = "w" if kind == UC_MEM_WRITE else m.byte(address)
''', '''        self.first, self.inside = [], False
        # the reads of a select in a record that the model has not
        # resolved, each (frame, effect, the instruction's offset), but
        # the reads of the routines of the list (buffer.S, ymxr_bfol to
        # ymxr_bstop), which read the list's state
        self.unresolved = []
        lists = (symbols.get("ymxr_bfol", 0), symbols.get("ymxr_brest", 0))
        select = [BUFFERED_WS + self.at["WS_FX"] + e * self.at["FX_SIZE"]
                  + self.at["FX_SELECT"] for e in range(4)]
        mark = self.at["FX_MARK"] - self.at["FX_SELECT"]

        def left(mu, address, size, data):
            self.inside = False

        def access(mu, kind, address, size, value, e):
            if not self.inside or self.suspended:
                return
            if self.first[-1][e] is None:
                self.first[-1][e] = "w" if kind == UC_MEM_WRITE else m.byte(address)
            if kind != UC_MEM_WRITE and self.recuts is not None \\
                    and m.byte(select[e] + mark) == self.recuts:
                pc = mu.reg_read(UC_M68K_REG_PC) - CODE
                if not lists[0] <= pc < lists[1]:
                    self.unresolved.append((len(self.first) - 1, e, pc))
''')

sub('''        head = self.heads[f]
        for e in range(4):
            if not self.tune.effects & 1 << e or not timers.claimed(e):
                continue
            read = self.first[f][e] if f < len(self.first) else None
''', '''        head = self.heads[f]
        for frame, e, pc in self.unresolved:
            if frame == f:
                return "frame %d, effect %d: the frame code reads the select at $%X of a" \\
                       " record whose recuts or start the model has not resolved" % (f, e, pc)
        for e in range(4):
            if not self.tune.effects & 1 << e or not timers.claimed(e):
                continue
            read = self.first[f][e] if f < len(self.first) else None
''')
open(P, 'w').write(s)
