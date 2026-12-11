"""Following under a cut, on the plain map core under the rig's Timers.
Usage: cutfol.py tune...  For each tune: run A, the plain core as it is;
and for each variant of following, run B, the same core where each
frame-time read of a control register returns following's answer (the
written value put back before the next instruction), as audible's
forced.py does. Following (buffer.S, ymxr_mfol) is per effect:

  now     as the tree has it: a start with bits 7, 6 and 5 of a source
          that plays once halts at R - 1 or its first marker, whatever
          the cut; a recut leaves the halt as it was
  cut     the halt at the running cut's last row L: L - F + 1 ticks past
          the start; a recut leaves the halt as it was
  end     as cut, and a recut of a followed source on a running timer
          ends the following: the timer reads as counting
  recut   as cut, and a recut of a followed source on a running timer
          moves the halt: k ticks before the recut's play call, the
          place p = F + k; L' - p + 1 more ticks where the new cut has p,
          and L' - F' + 1 where it does not

Per run: each read (frame, routine, effect, plain answer, following's);
each halt of a handler (frame, effect, MFP time); the chip and MFP writes
of each play call and tick; a digest of the machine at each frame's end.
Prints one line a tune and variant, and writes out/cutfol.json."""
import sys, os, bisect, re, struct, hashlib, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
from unicorn import UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_HOOK_CODE

CTRL = {0xFFFFFA19: [0], 0xFFFFFA1B: [2], 0xFFFFFA1D: [1, 3]}
SHIFT = [0, 0, 0, 4]
RMW = re.compile(r'_(r?stop|sel)$')
DIGIT = re.compile(r'^ymxr_[a-z]+(\d)_')
VARIANTS = os.environ.get('VARIANTS', 'now,cut,end,recut').split(',')
FRAMES = int(os.environ.get('FRAMES', '0'))
cores = {}


def core(eff):
    k = t.needs(eff)
    if k not in cores:
        code, sym = t.build(t.switched([], defer=k[0], lookup=True))
        labels = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
        halts = {}
        for n, a in sym.items():
            m = re.match(r'ymxr_[a-z]+([0-3])_halt$', n)
            if m and bytes(code[a:a + 2]) == b'\x02\x38':
                halts[t.CODE + a] = int(m.group(1))
        cores[k] = (code, sym, labels, [a for a, _ in labels], halts)
    return cores[k]


def label(labels, addrs, off):
    k = bisect.bisect_right(addrs, off) - 1
    return labels[k][1] if k >= 0 else hex(off)


def marker_stop(tune, src, target):
    """The row of the general handler's halt: the first marker row of the
    column the handler writes last, R - 1 without one; R - 1 for a
    counted source."""
    at, R, RR, columns = tune.sources[src]
    if tune.counted[src] or not columns:
        return R - 1
    col = min(t.TARGETS.get(target, [(0, 0)])[-1][1], len(columns) - 1)
    for k in range(R):
        if columns[col][k] & 0x80:
            return k
    return R - 1


class Fol:
    """Following of one effect, as the advance keeps it in the record."""

    def __init__(self, variant, tune):
        self.v, self.tune = variant, tune
        self.sel = 0            # FX_SELECT
        self.count = 0
        self.target = 0
        self.cut = 0            # FX_CUT
        self.crun = 0           # FX_CRUN
        self.end = None         # the halt tick's time of a followed source
        self.start = None       # (time, T, p0) of the followed start
        self.pend = None        # a start to follow, T after its play call
        self.notes = []

    def rows_of(self, n, R):
        if n == 0:
            return 0, R - 1
        F, L = self.tune.cuts[n - 1]
        return F, L

    def counts(self, now):
        if self.end is not None and self.end < now:
            self.sel, self.end, self.start = 0, None, None
        return self.sel != 0

    def row(self, r, e, f, now):
        tune = self.tune
        c = 14 + 4 * e
        tg, src, ctl, cnt = r[c:c + 4]
        cx = r[tune.cut_at + e] if tune.cut_at is not None else 0
        running = self.counts(now)
        if tg & 0x80:
            self.target = tg & 0x7F
        self.pend = None
        if src & 0x80:
            s = src & 0x7F
            if s and cx & 0x80:
                self.cut = cx & 0x7F
            if s == 0:
                self.sel = 0    # the halt frame stays (FX_FIRST kept)
            else:
                self.crun = self.cut
                self.end, self.start = None, None
                R, RR = tune.sources[s][1], tune.sources[s][2]
                if R == RR and ctl & 0xE0 == 0xE0 and ctl & 7:
                    self.pend = s
        elif cx & 0x80:
            self.cut = cx & 0x7F
            if running:
                old = self.crun
                self.crun = self.cut
                if self.v == 'end' and self.start is not None:
                    self.end, self.start = None, None
                    self.notes.append(('ended', f, e))
                if self.v == 'recut' and self.start is not None and old != self.crun:
                    st, T, p0, src_n = self.start
                    R = tune.sources[src_n][1]
                    k = -(-(now - st) // T) - 1
                    p = p0 + k
                    F2, L2 = self.rows_of(self.crun, R)
                    if F2 <= p <= L2:
                        j = k + (L2 - p) + 1
                    else:
                        j = k + (L2 - F2) + 1
                    self.end = st + j * T
                    self.notes.append(('refollow', f, e, k, p, F2, L2, j))
        if ctl & 0x80:
            self.sel = ctl & 7
            if cnt or ctl & 0x10:
                self.count = cnt
        elif cnt:
            self.count = cnt

    def follow(self, now, T):
        s = self.pend
        self.pend = None
        if s is None:
            return
        R = self.tune.sources[s][1]
        if self.v != 'now' and self.crun:
            F, L = self.rows_of(self.crun, R)
            fstop, p0 = L - F, F
        else:
            fstop = R - 1 if self.crun else marker_stop(self.tune, s, self.target)
            p0 = self.rows_of(self.crun, R)[0] if self.v != 'now' else 0
        self.end = now + (fstop + 1) * T
        self.start = (now, T, p0, s)


def frames_of(tune):
    if tune.RR < tune.R:
        return tune.R + 2 * (tune.R - tune.RR) + 2
    return tune.R + 2


def run(path, variant):
    file, bound, tune = info(path)
    code, sym, labels, addrs, halts = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    L = t.MFP_CLOCK / tune.rate
    frames = max(frames_of(tune), FRAMES)
    st = dict(on=False, f=-1, tick=None)
    fol = [Fol(variant or 'now', tune) for _ in range(4)]
    pre = [False] * 4
    written = [None] * 4
    reads, restore, halted = [], [], []

    def put_back(mu):
        for at, true, forced in restore:
            if bytes(mu.mem_read(at, len(true))) == forced:
                mu.mem_write(at, true)
        restore.clear()

    def hrestore(mu, address, size, data):
        if restore:
            put_back(mu)
    if variant:
        m.mu.hook_add(UC_HOOK_CODE, hrestore)

    def rd(mu, access, address, size, value, data):
        if not st['on'] or address not in CTRL:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if not t.CODE <= pc < t.CODE + len(code):
            return
        rname = label(labels, addrs, pc - t.CODE)
        v = bytes(mu.mem_read(address, 1))[0]
        d = DIGIT.match(rname)
        own = int(d.group(1)) if d else None
        if RMW.search(rname):
            return              # made at play by the buffered core
        new = v
        for e in CTRL[address]:
            if not tune.effects & 1 << e or own is not None and own != e:
                continue
            a = bool((v >> SHIFT[e]) & 7)
            b = bool(written[e]) if written[e] is not None else pre[e]
            reads.append((st['f'], rname, e, a, b))
            if variant and a != b:
                sel = (written[e] or fol[e].sel or 1) if b else 0
                new = (new & ~(7 << SHIFT[e])) | ((sel & 7) << SHIFT[e])
        if new != v:
            mu.mem_write(address, bytes([new]))
            restore.append((address, bytes([v]), bytes([new])))
    m.mu.hook_add(UC_HOOK_MEM_READ, rd)

    def wctl(mu, access, address, size, value, data):
        if not st['on'] or address not in CTRL:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        rname = label(labels, addrs, pc - t.CODE) if t.CODE <= pc < t.CODE + len(code) else ''
        old = bytes(mu.mem_read(address, 1))[0]
        new = value & 0xFF
        d = DIGIT.match(rname)
        for e in CTRL[address]:
            if d and int(d.group(1)) == e or (old >> SHIFT[e]) & 0x0F != (new >> SHIFT[e]) & 0x0F:
                written[e] = (new >> SHIFT[e]) & 7
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wctl, begin=0xFFFFFA19, end=0xFFFFFA1D)

    def hhalt(mu, address, size, e):
        halted.append((st['f'], e, st['tick']))
    for a, e in halts.items():
        m.mu.hook_add(UC_HOOK_CODE, hhalt, user_data=e, begin=a, end=a)

    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    events, digests, ends = [], [], []
    row_at = 0
    for f in range(frames):
        now = f * L
        row = tune.rows[row_at] if row_at < tune.R else None
        pre[:] = [c.counts(now) for c in fol]
        if row is not None:
            for e in range(4):
                if tune.effects & 1 << e:
                    fol[e].row(row, e, f, now)
        written[:] = [None] * 4
        st.update(on=True, f=f, tick=None)
        r = m.call('play', a0=t.WORK + 0x100)
        st['on'] = False
        if restore:
            put_back(m.mu)
        if row_at < tune.R:
            row_at += 1
            if row_at == tune.R:
                row_at = tune.RR
        frame = [('play', -1, 0, list(m.psg), list(m.mfp))]
        if r == 0xFFFFFFFF:
            events.append(frame)
            break
        timers.apply(m.mfp)
        for e in range(4):
            if fol[e].pend is not None:
                fol[e].follow(now, timers.period(e))
                ends.append((f, e, fol[e].end))
        for k in timers.due(L):
            st['tick'] = now + timers.now
            m.interrupt(t.TIMER[k]['vector'])
            frame.append(('tick', k, round(timers.now, 3), list(m.psg), list(m.mfp)))
            timers.apply(m.mfp)
        st['tick'] = None
        events.append(frame)
        h = hashlib.sha1()
        for lo, hi in ((0, 0x1000), (t.CODE, t.WORK), (t.WORK, t.WORK + 0x40000),
                       (0xFFFFFA00, 0xFFFFFA40)):
            h.update(bytes(m.mu.mem_read(lo, hi - lo)))
        h.update(repr((m.regs, timers.mode, timers.count, timers.pending,
                       [round(p, 6) for p in timers.phase], timers.left)).encode())
        digests.append(h.hexdigest())
    notes = [n for c in fol for n in c.notes]
    return dict(events=events, digests=digests, reads=reads, halted=halted, ends=ends,
                notes=notes, L=L, R=tune.R, RR=tune.RR)


def compare(a, b):
    n = min(len(a['events']), len(b['events']))
    diff = [f for f in range(n) if a['events'][f] != b['events'][f]]
    what = []
    for f in diff[:6]:
        pa, pb = a['events'][f], b['events'][f]
        w = []
        if pa[0][3] != pb[0][3]:
            w.append('play chip')
        if pa[0][4] != pb[0][4]:
            w.append('play mfp')
        ta = [(x[1], x[3]) for x in pa[1:]]
        tb = [(x[1], x[3]) for x in pb[1:]]
        if len(ta) != len(tb):
            w.append('ticks %d/%d' % (len(ta), len(tb)))
        elif ta != tb:
            w.append('tick chip')
        what.append((f, w))
    same = next((f for f in range(diff[-1] if diff else 0, min(len(a['digests']),
                 len(b['digests']))) if a['digests'][f] == b['digests'][f]), None) \
        if diff else None
    return dict(frames=len(diff), first=diff[0] if diff else None, what=what,
                last=diff[-1] if diff else None, same_again=same)


if __name__ == '__main__':
    out = {}
    for p in sys.argv[1:]:
        name = os.path.basename(p)
        a = run(p, None)
        if a is None:
            print('%-44s init -1' % name[:44])
            continue
        # following's halts against the handlers' halts, per variant
        res = {}
        for v in VARIANTS:
            b = run(p, v)
            off = [(f, r, e, x, y) for f, r, e, x, y in b['reads'] if x != y]
            cmp = compare(a, b)
            res[v] = dict(reads=len(b['reads']), off=off, cmp=cmp, ends=b['ends'],
                          halted=b['halted'], notes=b['notes'])
            print('%-44s %-5s reads %3d off %2d %-40s writes differ in %d frames%s' % (
                name[:44], v, len(b['reads']), len(off),
                ' '.join('%d:%s' % (f, r.replace('ymxr_', '')) for f, r, e, x, y in off[:3]),
                cmp['frames'], '' if not cmp['frames'] else ', first %d %s, machines equal again at %s'
                % (cmp['first'], cmp['what'][0][1], cmp['same_again'])), flush=True)
        out[name] = dict(R=a['R'], RR=a['RR'], L=a['L'], halted=a['halted'],
                         reads=len(a['reads']), variants=res)
    with open(os.path.join(D, 'out', os.environ.get('OUT', 'cutfol') + '.json'), 'w') as fh:
        json.dump(out, fh, indent=1, default=str)
