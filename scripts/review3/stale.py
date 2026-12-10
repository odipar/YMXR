"""-ticked with each read of an effect's FX_SELECT logged where the record
is a tracked timer whose lazy halt is due (FX_ST 1, R = RR, FX_END before
the play call of the frame the advance prepares): such a read is a read of
a stale select. Frames where the rig's WS_SKIP allowance flips the
compared select are counted. NOALLOW=1 drops the allowance.
usage: stale.py <rig flags and tunes>"""
import os, sys, bisect
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
from unicorn import UC_HOOK_MEM_READ
from unicorn.m68k_const import UC_M68K_REG_PC

NOALLOW = os.environ.get('NOALLOW') == '1'
report = {'reads': 0, 'stale': [], 'hidden': []}
_init = t.TickModel.__init__
_before = t.TickModel.before


def init(self, m, symbols, tune):
    _init(self, m, symbols, tune)
    at = self.at
    labels = sorted((v, k) for k, v in symbols.items() if not k.startswith('.'))
    starts = [v for v, _ in labels]

    def name(pc):
        i = bisect.bisect_right(starts, pc - t.CODE) - 1
        return '%s+%d' % (labels[i][1], pc - t.CODE - labels[i][0]) if i >= 0 else hex(pc)
    sel = {t.BUFFERED_WS + at['WS_FX'] + e * at['FX_SIZE'] + at['FX_SELECT']: e for e in range(4)}

    def read(mu, access, address, size, value, data):
        e = sel.get(address)
        if e is None:
            return
        report['reads'] += 1
        r = t.BUFFERED_WS + at['WS_FX'] + e * at['FX_SIZE']
        serial = len(self.heads) - 1
        L = m.long(t.BUFFERED_WS + at['WS_L']) * 256 + m.byte(t.BUFFERED_WS + at['WS_LF'])
        st = m.byte(r + at['FX_ST'])
        R, RR = m.word(r + at['FX_R']), m.word(r + at['FX_RR'])
        end = m.long(r + at['FX_END']) * 256 + m.byte(r + at['FX_TF'])
        if m.byte(r + at['FX_TRK']) and st == 1 and R == RR and end < serial * L:
            report['stale'].append((self.tune_name, serial, e, name(mu.reg_read(UC_M68K_REG_PC)),
                                    m.byte(r + at['FX_SELECT'])))
    for a in sel:
        m.mu.hook_add(UC_HOOK_MEM_READ, read, begin=a, end=a)
    self.tune_name = getattr(t, '_NAME', '?')


def before(self, f, timers):
    head = self.heads[f]
    for e in range(4):
        if not self.tune.effects & 1 << e or not timers.claimed(e) or self.loose[e]:
            continue
        record = head[e]
        if self.lazy and self.track[e] and record["FX_ST"] == 1 \
                and record["FX_R"] == record["FX_RR"] \
                and record["FX_END"] * 256 + record["FX_TF"] < f * self.L \
                and record["FX_SELECT"] & 7:
            report['hidden'].append((self.tune_name, f, e))
    if NOALLOW:
        was, self.lazy = self.lazy, False
        try:
            return _before(self, f, timers)
        finally:
            self.lazy = was
    return _before(self, f, timers)


t.TickModel.__init__ = init
t.TickModel.before = before
_pair = t.buffered_pair


def pair(path, *a, **k):
    t._NAME = os.path.basename(path)
    return _pair(path, *a, **k)


t.buffered_pair = pair
try:
    t.main()
finally:
    by = {}
    for name, f, e in report['hidden']:
        by.setdefault((name, e), []).append(f)
    print('FX_SELECT reads %d, stale %d' % (report['reads'], len(report['stale'])))
    for s in report['stale'][:20]:
        print('  stale read: %s frame %d effect %d at %s, select %d' % s)
    print('frames the allowance hides: %d' % len(report['hidden']))
    for (name, e), fs in sorted(by.items()):
        print('  %s effect %d: %d frames, %s' % (name[:40], e, len(fs), fs[:12]))
