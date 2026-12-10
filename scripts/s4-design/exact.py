"""Every frame-time read of a timer's state on the plain core, under the
rig's Timers, against pass 3a's cheap model: usage exact.py frames tune...
One JSON line a tune.

Reads, during a play call: a control register (whether a timer counts),
a vector (the running handler), a handler's place operand (where a source
is). For each read and each effect it concerns:
  a  the plain player's answer (the byte read; the rig's Model's place);
  b  the cheap model's: a source that plays once, started with bits 7, 6
     and 5 of the control column, halts at the start plus n x T (n the
     ticks to its first marker row, R for a source marked at its last
     row); every other timer reads as the last select of its rows; a
     place counts ticks at the period of the last start that reset both;
  c  a != b;
  d  the MFP cycles from the read's play call to the nearest tick that
     changes the answer: a halt of that timer for a control register, any
     tick of it for a place, a tick that moves the vector for a vector.
A read-modify-write of a control register (routines _stop, _rstop, _sel)
concerns the other timer of C and D alone, and the buffered player makes
it at play.
"""
import sys, bisect, collections, json, re, math, struct
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s4-design/tools')
from common import *
from unicorn import UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_HOOK_CODE

CTRL = {0xFFFFFA19: [0], 0xFFFFFA1B: [2], 0xFFFFFA1D: [1, 3]}
SHIFT = [0, 0, 0, 4]
VEC = {t.TIMER[i]['vector']: i for i in range(4)}
RMW = re.compile(r'_(r?stop|sel)$')
DIGIT = re.compile(r'^ymxr_[a-z]+(\d)_')
cores = {}

ABS = os.environ.get('ABS') == '1'
if ABS:
    t.PCREL = False

def core(eff):
    k = t.needs(eff)
    if k not in cores:
        code, sym = t.build(t.switched(['-dYMXR_PCREL=0'] if ABS else [], defer=k[0], lookup=k[1]))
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
    """The ticks from place p to the tick that plays the source's end: its
    first marker row at p or past it, the last row of a counted source."""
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
    """Pass 3a's model of one effect, from the rows alone."""
    def __init__(self):
        self.sel = 0          # the last select the rows wrote
        self.count = 0
        self.target = 0
        self.end = None       # the halt's time of a followed source
        self.anchor = None    # (time, T, src) of the last start resetting both
        self.pend = None      # a followed start of this frame, T to come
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
            # a select without a start: the following goes on to its end
            # where the select is not 0, and the timer reads as this select
            # once the end has passed
            if not ctl & 7 or self.end is not None and self.end < now:
                self.end = None

def run(path, frames):
    file, bound, tune = info(path)
    code, sym, labels, addrs, heads = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    once = {n for n, s in enumerate(tune.sources) if s and s[2] == s[1]}
    L = t.MFP_CLOCK / tune.rate
    G = 506 if tune.syncs else 100
    if frames == 0:
        frames = min(tune.R + (tune.R - tune.RR) + 2, int(os.environ.get('MAXF', '1000000')))
    model = t.Model(tune)
    if tune.copy:
        model.fv_at = t.CODE + sym['ymxr_fv']
        model.fv_stride = t.equate('FV_STRIDE', sym)
    st = dict(on=False, j=-1, reads=[])
    def hcode(mu, address, size, data):
        if st['on']:
            st['j'] = heads[address]
    for a in heads:
        m.mu.hook_add(UC_HOOK_CODE, hcode, begin=a, end=a)
    def rd(mu, access, address, size, value, data):
        if not st['on']:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if not t.CODE <= pc < t.CODE + len(code):
            return
        rname = label(labels, addrs, pc - t.CODE)[0]
        if address in CTRL:
            v = bytes(mu.mem_read(address, 1))[0]
            st['reads'].append(('ctrl', rname, address, v, st['j']))
        elif address in VEC and size == 4 or address - 2 in VEC and size == 2:
            a = address if address in VEC else address - 2
            st['reads'].append(('vector', rname, a, (m.long(a), vec_frame[a]), st['j']))
        elif t.CODE <= address < t.CODE + len(code):
            lname, off = label(labels, addrs, address - t.CODE)
            if lname == rname:
                return
            d = DIGIT.match(lname)
            if d and re.search(r'(_row|_ptr|_place)', lname) or re.search(r'_(same|runrow)', rname):
                st['reads'].append(('place', rname, lname, int(d.group(1)) if d else None, st['j']))
    m.mu.hook_add(UC_HOOK_MEM_READ, rd)
    vec_frame = {a: m.long(a) for a in VEC}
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
        st['reads'].append(('write', rname, address, (old, value & 0xFF), st['j']))
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wctl, begin=0xFFFFFA19, end=0xFFFFFA1D)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    cheap = [Cheap() for _ in range(4)]
    ticks = [[] for _ in range(4)]
    halts = [[] for _ in range(4)]
    events = [[] for _ in range(4)]    # play calls that start or stop a timer
    anchor = [None] * 4                # frame of the timer's last restart
    vec_written = {a: m.long(a) for a in VEC}
    vec_moves = []                     # ticks that move a vector
    out = []                           # evaluated reads
    for f in range(frames):
        now = f * L
        row = tune.rows[model.row] if model.row < tune.R else None
        pre = [(c.counts(now), c.anchor) for c in cheap]
        pre_place = [dict(model.fx[e]) for e in range(4)]
        post = []
        if row is not None:
            for e in range(4):
                if tune.effects & 1 << e:
                    cheap[e].row(tune, row, e, once, now)
        post = [(c.counts(now), c.anchor) for c in cheap]
        st.update(on=True, j=-1, reads=[], vw=False)
        mfp0 = len(m.mfp)
        r = m.call('play', a0=t.WORK + 0x100)
        st['on'] = False
        if r == 0xFFFFFFFF:
            break
        try:
            model.frame()
        except Exception:
            pass
        restarts0 = list(timers.restarts)
        mode0 = list(timers.mode)
        for reg, val in m.mfp:
            pass
        timers.apply(m.mfp)
        for a in VEC:
            vec_written[a] = m.long(a)
            vec_frame[a] = m.long(a)
        anchor_pre = list(anchor)
        for e in range(4):
            if timers.restarts[e] != restarts0[e]:
                anchor[e] = f
                events[e].append(now)
            elif mode0[e] and not timers.mode[e]:
                events[e].append(now)
            c = cheap[e]
            if c.pend is not None:
                T = timers.period(e)
                if c.pend in once:
                    c.end = now + ticks_to_end(tune, c.pend, c.target) * T
                c.anchor = (now, T, c.pend)
                c.pend = None
        # the reads of this play call
        written = [None] * 4
        for kind, rname, a, v, j in st['reads']:
            if kind == 'write':
                d = DIGIT.match(rname)
                own = int(d.group(1)) if d else j
                old, new = v
                for e in CTRL[a]:
                    if e == own or (old >> SHIFT[e]) & 0x0F != (new >> SHIFT[e]) & 0x0F:
                        written[e] = (new >> SHIFT[e]) & 7
                continue
            if kind == 'ctrl':
                d = DIGIT.match(rname)
                own = int(d.group(1)) if d else None
                rmw = bool(RMW.search(rname))
                for e in CTRL[a]:
                    if not tune.effects & 1 << e:
                        continue
                    if rmw and (own == e or own is None):
                        continue
                    if own is not None and not rmw and own != e:
                        continue
                    ans = bool((v >> SHIFT[e]) & 7)
                    # the advance knows its frame's writes; past them, the
                    # cheap model's answer before the row
                    cb = bool(written[e]) if written[e] is not None else pre[e][0]
                    out.append(dict(kind='rmw' if rmw else 'counts', routine=rname, e=e, f=f,
                                    t=now, a=ans, b=cb, anchor=anchor_pre[e]))
            elif kind == 'vector':
                e = VEC[a]
                out.append(dict(kind='vector', routine=rname, e=e, f=f, t=now,
                                a=v[0], b=v[1], anchor=anchor_pre[e]))
            else:
                e = v if v is not None else j
                if e is None or e < 0 or e > 3:
                    continue
                fx = pre_place[e]
                anc = pre[e][1]
                pb = None
                if anc is not None:
                    ts, T, s = anc
                    at, R, RR, columns = tune.sources[s]
                    n = max(0, math.ceil((now - ts) / T) - 1) if T else 0
                    if s in once:
                        k = ticks_to_end(tune, s, cheap[e].target) - 1
                        pb = n if n <= k else k
                    else:
                        pb = n if n < R else RR + (n - R) % max(1, R - RR)
                out.append(dict(kind='place', routine=rname, e=e, f=f, t=now,
                                a=fx.get('place'), b=pb, anchor=anchor_pre[e]))
        # the ticks of the frame
        for k in timers.due(L):
            when = now + timers.now
            ticks[k].append(when)
            try:
                model.tick(k)
            except Exception:
                pass
            m.interrupt(t.TIMER[k]['vector'])
            mode1 = list(timers.mode)
            timers.apply(m.mfp)
            for e in range(4):
                if mode1[e] and not timers.mode[e]:
                    halts[e].append(when)
            for a in VEC:
                if m.long(a) != vec_written[a]:
                    vec_moves.append((VEC[a], when))
                    vec_written[a] = m.long(a)
    nframes = f + 1
    # margins
    def nearest(times, t0, evs):
        best = None
        i = bisect.bisect_left(times, t0)
        for h in (times[i - 1] if i > 0 else None, times[i] if i < len(times) else None):
            if h is None:
                continue
            lo, hi = min(h, t0), max(h, t0)
            # a play call that starts or stops the timer in between ends the run
            if any(lo < x < hi or (x == t0 and h > t0) for x in evs):
                continue
            dist = abs(h - t0)
            if best is None or dist < best:
                best = dist
        return best
    for x in out:
        e = x['e']
        if x['kind'] in ('counts', 'rmw'):
            x['d'] = nearest(halts[e], x['t'], events[e])
            i = bisect.bisect_left(halts[e], x['t'])
            h = halts[e][i - 1] if i > 0 else None
            x['halted'] = x['a'] is False and h is not None and not any(h < y < x['t'] for y in events[e])
        elif x['kind'] == 'place':
            x['d'] = nearest(ticks[e], x['t'], [])
        else:
            mv = sorted(w for k, w in vec_moves if k == e)
            x['d'] = nearest(mv, x['t'], [])
        x['c'] = x['a'] != x['b']
        n = x['f'] - x['anchor'] if x['anchor'] is not None else x['f']
        x['drift'] = 0.01 * L * n + G
    return tune, nframes, out, sum(map(len, halts)), sum(map(len, ticks)), G

if __name__ == '__main__':
    frames = int(sys.argv[1])
    label_set = os.environ.get('SET', '')
    for p in sys.argv[2:]:
        name = os.path.basename(p)
        try:
            r = run(p, frames)
        except Exception as ex:
            print(json.dumps(dict(set=label_set, name=name, error=repr(ex)[:160])), flush=True)
            continue
        if r is None:
            print(json.dumps(dict(set=label_set, name=name, error='init -1')), flush=True)
            continue
        tune, n, out, nh, nt, G = r
        by = collections.defaultdict(lambda: dict(reads=0, differ=0, halted=0, dmin=None, flip=0, routines=collections.Counter(), droutines=collections.Counter()))
        for x in out:
            b = by[x['kind']]
            b['reads'] += 1
            if x.get('halted'):
                b['halted'] += 1
            b['routines'][x['routine']] += 1
            if x['c']:
                b['differ'] += 1
                b['droutines'][x['routine']] += 1
            if x['d'] is not None:
                if b['dmin'] is None or x['d'] < b['dmin'][0]:
                    b['dmin'] = (round(x['d']), round(x['drift']), x['f'], x['e'], x['routine'])
                if x['d'] < x['drift']:
                    b['flip'] += 1
        res = dict(set=label_set, name=name, abs=ABS, R=tune.R, RR=tune.RR, effects='%02X' % tune.effects, frames=n, halts=nh,
                   ticks=nt, G=G, L=t.MFP_CLOCK / tune.rate,
                   reads={k: dict(v, routines=dict(v['routines']), droutines=dict(v['droutines']))
                          for k, v in by.items()},
                   samples=[x for x in out if x['c'] and x['kind'] == 'counts'][:4])
        print(json.dumps(res, default=str), flush=True)
