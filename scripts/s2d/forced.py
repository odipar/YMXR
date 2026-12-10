"""The plain core under the rig's Timers, as exact.py runs it, twice: as it
is (run A), and with each frame-time read of whether a timer counts or of
a vector made to return following's answer where following (pass 3a's
rule, exact.py's b) differs from the plain answer (run B). Usage:
forced.py out.pickle tune...  Each run has its own Timers, fed by its own
MFP writes. Per run: the events of each frame (the play call's and each
tick's chip and MFP writes, with their times), each read with a, b and
whether it was forced, and a digest of the machine and the timers at the
end of each frame."""
import sys, os, bisect, re, math, struct, hashlib, pickle
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common import *
from unicorn import UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_HOOK_CODE

CTRL = {0xFFFFFA19: [0], 0xFFFFFA1B: [2], 0xFFFFFA1D: [1, 3]}
SHIFT = [0, 0, 0, 4]
VEC = {t.TIMER[i]['vector']: i for i in range(4)}
RMW = re.compile(r'_(r?stop|sel)$')
DIGIT = re.compile(r'^ymxr_[a-z]+(\d)_')
cores = {}
# the kinds of read a forced run forces
KINDS = os.environ.get('KINDS', 'counts,vector').split(',')


def core(eff):
    k = t.needs(eff)
    if k not in cores:
        code, sym = t.build(t.switched([], defer=k[0], lookup=k[1]))
        labels = sorted((sym[n], n) for n in sym.text if not n.startswith('.'))
        heads = {}
        for a, n in labels:
            m = re.match(r'ymxr_tick(\d)_(over|head)$', n)
            if m:
                heads[t.CODE + a] = int(m.group(1))
        cores[k] = (code, sym, labels, [a for a, _ in labels], heads)
    return cores[k]


def label(labels, addrs, off):
    k = bisect.bisect_right(addrs, off) - 1
    return (labels[k][1], off - labels[k][0]) if k >= 0 else (hex(off), 0)


def ticks_to_end(tune, src, target, p=0):
    at, R, RR, columns = tune.sources[src]
    if tune.counted[src] or not columns:
        return R - p
    col = t.TARGETS.get(target, [(0, 0)])[-1][1]
    col = min(col, len(columns) - 1)
    for k in range(p, R):
        if columns[col][k] & 0x80:
            return k - p + 1
    return R - p


class Cheap:
    """Pass 3a's model of one effect, from the rows alone (exact.py)."""
    def __init__(self):
        self.sel = 0
        self.count = 0
        self.target = 0
        self.end = None
        self.anchor = None
        self.pend = None

    def counts(self, now):
        if self.end is not None and self.end < now:
            return False
        return self.sel != 0

    def row(self, tune, r, e, once, now):
        c = 14 + 4 * e
        tg, src, ctl, cnt = r[c:c + 4]
        if tg & 0x80:
            self.target = tg & 0x7F
        if ctl & 0x80:
            self.sel = ctl & 7
            if cnt or ctl & 0x10:
                self.count = cnt
        elif cnt:
            self.count = cnt
        self.pend = None
        if src & 0x80:
            s = src & 0x7F
            self.end = None
            if s == 0:
                self.sel = 0
                self.anchor = None
                return
            if ctl & 0xE0 == 0xE0:
                self.pend = s
            else:
                self.anchor = None
        elif ctl & 0x80:
            if not ctl & 7 or self.end is not None and self.end < now:
                self.end = None


# one chip write takes about 32 CPU cycles: the writes of a call are
# placed this many MFP cycles apart from its start
SPACING = 32 * t.MFP_CLOCK / t.CPU_CLOCK


def frames_of(tune):
    if tune.RR < tune.R:
        return tune.R + 2 * (tune.R - tune.RR) + 2
    return tune.R + 2


def run(path, force, frames=None):
    file, bound, tune = info(path)
    code, sym, labels, addrs, heads = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    once = {n for n, s in enumerate(tune.sources) if s and s[2] == s[1]}
    L = t.MFP_CLOCK / tune.rate
    if frames is None:
        frames = max(frames_of(tune), int(os.environ.get('FRAMES', '0')))
    st = dict(on=False, j=-1, f=-1, kept=0)
    cheap = [Cheap() for _ in range(4)]
    pre = [(False, None)] * 4
    written = [None] * 4
    vec_frame = {a: m.long(a) for a in VEC}
    reads = []
    restore = []

    def hcode(mu, address, size, data):
        if st['on']:
            st['j'] = heads[address]
    for a in heads:
        m.mu.hook_add(UC_HOOK_CODE, hcode, begin=a, end=a)

    def put_back(mu):
        for at, true, forced in restore:
            if bytes(mu.mem_read(at, len(true))) == forced:
                mu.mem_write(at, true)
            else:
                st['kept'] += 1     # the reading instruction wrote it: its write stays
        restore.clear()

    def hrestore(mu, address, size, data):
        if restore:
            put_back(mu)
    if force:
        m.mu.hook_add(UC_HOOK_CODE, hrestore)

    def rd(mu, access, address, size, value, data):
        if not st['on']:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if not t.CODE <= pc < t.CODE + len(code):
            return
        rname = label(labels, addrs, pc - t.CODE)[0]
        if address in CTRL:
            v = bytes(mu.mem_read(address, 1))[0]
            d = DIGIT.match(rname)
            own = int(d.group(1)) if d else None
            rmw = bool(RMW.search(rname))
            new = v
            for e in CTRL[address]:
                if not tune.effects & 1 << e:
                    continue
                if rmw and (own == e or own is None):
                    continue
                if own is not None and not rmw and own != e:
                    continue
                ans = bool((v >> SHIFT[e]) & 7)
                cb = bool(written[e]) if written[e] is not None else pre[e][0]
                rec = dict(kind='rmw' if rmw else 'counts', routine=rname, e=e, f=st['f'],
                           a=ans, b=cb, forced=False)
                if force and 'counts' in KINDS and not rmw and ans != cb:
                    sel = (written[e] or cheap[e].sel or 1) if cb else 0
                    new = (new & ~(7 << SHIFT[e])) | ((sel & 7) << SHIFT[e])
                    rec['forced'] = True
                reads.append(rec)
            if new != v:
                mu.mem_write(address, bytes([new]))
                restore.append((address, bytes([v]), bytes([new])))
        elif address in VEC and size == 4 or address - 2 in VEC and size == 2:
            a = address if address in VEC else address - 2
            cur = m.long(a)
            rec = dict(kind='vector', routine=rname, e=VEC[a], f=st['f'], a=cur,
                       b=vec_frame[a], forced=False)
            if force and 'vector' in KINDS and cur != vec_frame[a]:
                forced = struct.pack('>I', vec_frame[a])
                mu.mem_write(a, forced)
                restore.append((a, struct.pack('>I', cur), forced))
                rec['forced'] = True
            reads.append(rec)
    m.mu.hook_add(UC_HOOK_MEM_READ, rd)

    def wr(mu, access, address, size, value, data):
        if st['on']:
            for a in VEC:
                if a <= address < a + 4:
                    b = bytearray(struct.pack('>I', vec_frame[a]))
                    b[address - a:address - a + size] = value.to_bytes(8, 'big', signed=value < 0)[-size:]
                    vec_frame[a] = struct.unpack('>I', bytes(b[:4]))[0]
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wr, begin=0x110, end=0x137)

    def wctl(mu, access, address, size, value, data):
        if not st['on'] or address not in CTRL:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        rname = label(labels, addrs, pc - t.CODE)[0] if t.CODE <= pc < t.CODE + len(code) else hex(pc)
        old = bytes(mu.mem_read(address, 1))[0]
        new = value & 0xFF
        d = DIGIT.match(rname)
        own = int(d.group(1)) if d else st['j']
        for e in CTRL[address]:
            if e == own or (old >> SHIFT[e]) & 0x0F != (new >> SHIFT[e]) & 0x0F:
                written[e] = (new >> SHIFT[e]) & 7
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wctl, begin=0xFFFFFA19, end=0xFFFFFA1D)

    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    events, digests = [], []
    row_at = 0
    ended = None
    for f in range(frames):
        now = f * L
        row = tune.rows[row_at] if row_at < tune.R else None
        pre[:] = [(c.counts(now), c.anchor) for c in cheap]
        if row is not None:
            for e in range(4):
                if tune.effects & 1 << e:
                    cheap[e].row(tune, row, e, once, now)
        written[:] = [None] * 4
        st.update(on=True, j=-1, f=f)
        r = m.call('play', a0=t.WORK + 0x100)
        st['on'] = False
        if restore:
            put_back(m.mu)
        if row_at < tune.R:
            row_at += 1
            if row_at == tune.R:
                row_at = tune.RR
        frame = [('play', -1, now, list(m.psg), list(m.mfp))]
        if r == 0xFFFFFFFF:
            events.append(frame)
            ended = f
            break
        timers.apply(m.mfp)
        for a in VEC:
            vec_frame[a] = m.long(a)
        for e in range(4):
            c = cheap[e]
            if c.pend is not None:
                T = timers.period(e)
                if c.pend in once:
                    c.end = now + ticks_to_end(tune, c.pend, c.target) * T
                c.anchor = (now, T, c.pend)
                c.pend = None
        for k in timers.due(L):
            when = now + timers.now
            m.interrupt(t.TIMER[k]['vector'])
            frame.append(('tick', k, when, list(m.psg), list(m.mfp)))
            timers.apply(m.mfp)
        events.append(frame)
        h = hashlib.sha1()
        for lo, hi in ((0, 0x1000), (t.CODE, t.WORK), (t.WORK, t.WORK + 0x40000),
                       (0xFFFFFA00, 0xFFFFFA40)):
            h.update(bytes(m.mu.mem_read(lo, hi - lo)))
        h.update(repr((m.regs, m.select, timers.mode, timers.count, timers.pending,
                       [round(p, 6) for p in timers.phase], timers.left, timers.ier,
                       timers.imr)).encode())
        digests.append(h.hexdigest())
    return dict(name=os.path.basename(path), R=tune.R, RR=tune.RR, rate=tune.rate, L=L,
                effects=tune.effects, frames=len(events), ended=ended, events=events,
                reads=reads, digests=digests, kept=st['kept'], force=force,
                _m=m, _timers=timers, _sym=sym)


if __name__ == '__main__':
    out = {}
    for p in sys.argv[2:]:
        name = os.path.basename(p)
        try:
            a = run(p, False)
            b = run(p, True)
            for x in (a, b):
                for k in ('_m', '_timers', '_sym'):
                    x.pop(k, None)
            out[name] = (a, b)
            na = sum(1 for x in b['reads'] if x['forced'])
            print('%-60s frames %d forced %d kept %d' % (name[:60], a['frames'], na, b['kept']),
                  flush=True)
        except Exception as ex:
            import traceback
            traceback.print_exc()
            print('%-60s error %r' % (name[:60], ex), flush=True)
    with open(sys.argv[1], 'wb') as fh:
        pickle.dump(out, fh)
