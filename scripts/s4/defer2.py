"""Each deferred start of a tune on the plain core under the rig's Timers,
against following extended to the running source of an armed start.
usage: defer.py frames tune...   (0 frames: a first pass and a loop)
One JSON line a tune.

Following, per effect, from the rows and its own ticks alone:
  the phase is known after a restart that loads the counter (K bit 6, or a
  select after a halt at a tick), and kept across a select or count equal
  to the running one, a count written alone (the next reload), and a
  pending start performed at a tick (bit 6: a restart there; otherwise the
  old count at the new prescaler, then the new period);
  the place is known after bit 5, and kept modulo R from a known place.
Each followed tick is checked against the rig's: a tick off by more than a
cycle drops the phase.
"""
import sys, json, math, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s4/dfr')
from exact import *

P = t.PRESCALER
STRICT = os.environ.get('STRICT') == '1'   # pass 3a's rule: a start with bits 7, 6 and 5 alone
RULES = '' if STRICT else os.environ.get('RULES', '1234')
FORCE = False
EVENTS = []
FORCED = []
import struct
from unicorn import UC_HOOK_CODE as _HC
PLAYSIDE = re.compile(r'claim|restore')

class Follow:
    def __init__(self):
        self.run = False      # True, False, or None where unknown
        self.next = None      # the time of the next tick, None unknown
        self.N = 0            # the count, the data register
        self.Nnext = None     # a count written to a running timer
        self.sel = 0
        self.place = None     # the row the next tick reads, None unknown
        self.src = 0
        self.crun = 0
        self.target = 0
        self.using = 0
        self.pending = None
        self.reloaded = True  # a stopped counter loaded: a select starts a whole period
        self.lost = 0
        self.left = None      # the count a stop at a row left, where the phase was known
        self.moved = False    # a followed tick performed a start since the frame wrote the vector

    def T(self):
        return P[self.sel] * (self.N or 256)

def rows_of(tune, cut, R):
    return (0, R - 1) if cut == 0 else tune.cuts[cut - 1]

def is_last(tune, model, fo, using):
    at, R, RR, columns = tune.sources[fo.src]
    F, L = rows_of(tune, fo.crun, R)
    if fo.crun or tune.counted[fo.src] or (tune.copy and fo.src == tune.copy):
        return fo.place == L
    return bool(columns[t.TARGETS[using][-1][1]][fo.place] & 0x80)

def loop_row(tune, fo):
    at, R, RR, columns = tune.sources[fo.src]
    F, L = rows_of(tune, fo.crun, R)
    return RR if F <= RR <= L else F

def run(path, frames):
    file, bound, tune = info(path)
    code, sym, labels, addrs, heads = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    L = t.MFP_CLOCK / tune.rate
    G = 506 if tune.syncs else 100
    if frames == 0:
        frames = tune.R + (tune.R - tune.RR) + 2
    model = t.Model(tune)
    if tune.copy:
        model.fv_at = t.CODE + sym['ymxr_fv']
        model.fv_stride = t.equate('FV_STRIDE', sym)
    st = dict(on=False, reads=set(), f=0)
    vec_frame = {}
    fw = [False] * 4                 # the frame wrote the effect's vector
    cw = [None] * 4                  # the frame wrote the effect's select
    xreads = []                      # (kind, e, f, a, b, routine)
    restore = []
    EVENTS.clear(); FORCED.clear()
    armed_at = [t.WORK + 0x100 + t.equate('WS_FX', sym) + e * t.equate('FX_SIZE', sym)
                + t.equate('FX_ARMED', sym) for e in range(4)] if 'FX_ARMED' in sym else None
    def put_back(mu, address, size, data):
        if restore:
            for at, true, forced in restore:
                if bytes(mu.mem_read(at, len(true))) == forced:
                    mu.mem_write(at, true)
            restore.clear()
    if FORCE:
        m.mu.hook_add(_HC, put_back)
    def rd(mu, access, address, size, value, data):
        if not st['on']:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if not t.CODE <= pc < t.CODE + len(code):
            return
        rname = label(labels, addrs, pc - t.CODE)[0]
        if address in CTRL and not RMW.search(rname):
            d = DIGIT.match(rname)
            v = bytes(mu.mem_read(address, 1))[0]
            for e in CTRL[address]:
                if not tune.effects & 1 << e:
                    continue
                if d is None or int(d.group(1)) == e:
                    st['reads'].add(('counts', e, rname))
                    b = cw[e] if cw[e] is not None else fol[e].run
                    a_ = bool((v >> SHIFT[e]) & 7)
                    xreads.append(('counts', e, st['f'], a_, b, rname))
                    if FORCE and b is not None and a_ != b and not PLAYSIDE.search(rname):
                        sel = (fol[e].sel or 1) if b else 0
                        new = (v & ~(7 << SHIFT[e]) & 0xFF) | ((sel & 7) << SHIFT[e])
                        mu.mem_write(address, bytes([new]))
                        restore.append((address, bytes([v]), bytes([new])))
                        FORCED.append(('counts', e, st['f'], rname))
                        v = new
        elif address in VEC and size == 4 or address - 2 in VEC and size == 2:
            a = address if address in VEC else address - 2
            e = VEC[a]
            st['reads'].add(('vector', e, rname))
            moved = m.long(a) != vec_frame[a] and not fw[e]
            b = False if fw[e] else fol[e].moved
            xreads.append(('vector', e, st['f'], moved, b, rname))
            if FORCE and b is not None and moved != b and armed_at is not None:
                cur = struct.pack('>I', m.long(a))
                want = struct.pack('>I', m.long(armed_at[e]) if b else vec_frame[a])
                mu.mem_write(a, want)
                restore.append((a, cur, want))
                FORCED.append(('vector', e, st['f'], rname))
    m.mu.hook_add(UC_HOOK_MEM_READ, rd)
    def wr(mu, access, address, size, value, data):
        if not st['on']:
            return
        for a in VEC:
            if a <= address < a + 4:
                fw[VEC[a]] = True
        if address in CTRL:
            for e in CTRL[address]:
                old = bytes(mu.mem_read(address, 1))[0]
                if (old >> SHIFT[e]) & 0x0F != (value >> SHIFT[e]) & 0x0F:
                    cw[e] = bool((value >> SHIFT[e]) & 7)
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wr, begin=0x110, end=0x137)
    m.mu.hook_add(UC_HOOK_MEM_WRITE, wr, begin=0xFFFFFA19, end=0xFFFFFA1D)
    for a in VEC:
        vec_frame[a] = m.long(a)
    halts, moves = [[] for _ in range(4)], [[] for _ in range(4)]
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    fol = [Follow() for _ in range(4)]
    recs, active = [], [None] * 4
    reads = []                       # per frame, the reads
    restart = [0] * 4                # frame of the timer's last restart
    for f in range(frames):
        now = f * L
        row = tune.rows[model.row] if model.row < tune.R else None
        pre_pend = [model.fx[e]['pending'] for e in range(4)]
        st.update(on=True, reads=set(), f=f)
        fw[:] = [False] * 4
        cw[:] = [None] * 4
        r0 = list(timers.restarts)
        if m.call('play', a0=t.WORK + 0x100) == 0xFFFFFFFF:
            break
        st['on'] = False
        put_back(m.mu, 0, 0, None)
        EVENTS.append(('play', f, -1, tuple(m.psg), tuple(m.mfp)))
        model.frame()
        timers.apply(m.mfp)
        reads.append(st['reads'])
        for a in VEC:
            vec_frame[a] = m.long(a)
            fol[VEC[a]].moved = False
        for e in range(4):
            if timers.restarts[e] != r0[e]:
                restart[e] = f
        # following's row, at the play call
        if row is not None:
            for e in range(4):
                if not tune.effects & 1 << e:
                    continue
                c = 14 + 4 * e
                tg, S, K, N = row[c:c + 4]
                fo = fol[e]
                if tg & 0x80:
                    fo.target = tg & 0x7F
                deferred = K & 0x80 and K & 0x08 and S & 0x80 and S & 0x7F
                if deferred:
                    rec = dict(f=f, e=e, K='%02X' % K, src=S & 0x7F,
                               plain='armed' if model.fx[e]['pending'] else 'now',
                               fol={True: 'armed', False: 'now', None: '?'}[fo.run],
                               phase=fo.next is not None, place=fo.place is not None,
                               since=f - restart[e], reads_at=sorted({k for k, x, _ in st['reads'] if x == e}))
                    if active[e] is not None:
                        active[e]['end'] = ('replaced', f)
                    recs.append(rec)
                    active[e] = rec if model.fx[e]['pending'] else None
                    if fo.run:
                        p = model.fx[e]['pending'] or dict(
                            source=S & 0x7F, using=fo.target, reset=bool(K & 0x20),
                            select=K & 7, count=N if N or K & 0x10 else fo.N,
                            mapping=0, cut=model.fx[e]['cut'])
                        fo.pending = dict(p, b6=bool(K & 0x40))
                        continue
                    # following counts it a start at the frame
                elif pre_pend[e] and model.fx[e]['pending'] is None and active[e] is not None \
                        and 'end' not in active[e]:
                    active[e]['end'] = ('dropped', f)
                    active[e] = None
                if S & 0x80:
                    s = S & 0x7F
                    fo.pending = None
                    if s == 0:
                        fo.left = None
                        if fo.run and fo.next is not None:
                            fo.left = max(1, math.ceil((fo.next - now) / P[fo.sel]))
                        fo.run, fo.next, fo.reloaded = False, None, False
                    else:
                      at, R2, RR2, cols = tune.sources[s]
                      cut = model.fx[e]['crun'] if model.fx[e]['source'] == s else model.fx[e]['cut']
                      F2, L2 = rows_of(tune, cut, R2)
                      if K & 0x80 and K & 0x20:
                          fo.place = F2
                      elif fo.place is not None and '3' in RULES:
                          p = fo.place % R2
                          fo.place = p if F2 <= p <= L2 else F2
                      else:
                          fo.place = None
                      fo.src, fo.crun, fo.using = s, cut, fo.target
                X = row[tune.cut_at + e] if tune.cut_at is not None else 0
                if X & 0x80 and not S & 0x80 and fo.src and fo.run:
                    fo.crun = X & 0x7F
                    if fo.place is not None:
                        F2, L2 = rows_of(tune, fo.crun, tune.sources[fo.src][1])
                        if not F2 <= fo.place <= L2:
                            fo.place = F2
                if K & 0x80:
                    newN = N if N or K & 0x10 else fo.N
                    if fo.run is False and (N or K & 0x50):
                        fo.reloaded, fo.left = True, None
                    if K & 0x40 or fo.run is False and (fo.reloaded or fo.left is not None):
                        left = None if K & 0x40 or fo.reloaded else fo.left
                        fo.N, fo.sel, fo.Nnext = newN, K & 7, None
                        fo.run = bool(fo.sel)
                        fo.next = (now + (P[fo.sel] * left if left else fo.T())) if fo.run else None
                        fo.reloaded, fo.left = False, None
                        if '1' not in RULES and not (K & 0x60 == 0x60 and S & 0x80 and S & 0x7F):
                            fo.next = None
                    elif fo.run is True and (K & 7) == fo.sel:
                        if newN != fo.N:
                            fo.Nnext = newN
                        if '2' not in RULES:
                            fo.next = None
                    else:
                        fo.N, fo.sel = newN, K & 7
                        fo.run = bool(fo.sel) if fo.run is not None else (bool(fo.sel) or None)
                        fo.next = None
                    if K & 0x20 and not S & 0x80 and fo.src:
                        at, R2, RR2, cols = tune.sources[fo.src]
                        fo.place = rows_of(tune, fo.crun, R2)[0]
                elif N:
                    if fo.run is False:
                        fo.N, fo.reloaded, fo.left = N, True, None
                    else:
                        fo.Nnext = N
                        if '2' not in RULES:
                            fo.next = None
        # the frame's ticks, the rig's and following's
        for k in timers.due(L):
            when = now + timers.now
            fo = fol[k]
            if fo.next is not None and abs(fo.next - when) > 1:
                fo.next = None
                fo.lost += 1
            try:
                res = model.tick(k)
            except TypeError:
                res = None
            what = res[1] if res else None
            mode0 = timers.mode[k]
            v0 = m.long(t.TIMER[k]['vector'])
            m.interrupt(t.TIMER[k]['vector'])
            EVENTS.append(('tick', f, k, tuple(m.psg), tuple(m.mfp)))
            timers.apply(m.mfp)
            if mode0 and not timers.mode[k]:
                halts[k].append(when)
            if m.long(t.TIMER[k]['vector']) != v0:
                moves[k].append(when)
            perf = None
            if fo.next is not None and fo.place is not None and fo.src:
                T = fo.T()
                if fo.Nnext is not None:
                    fo.N, fo.Nnext = fo.Nnext, None
                if is_last(tune, model, fo, fo.using):
                    p = fo.pending
                    if p:
                        at, R, RR, cols = tune.sources[fo.src]
                        F, Lr = rows_of(tune, fo.crun, R)
                        R2 = tune.sources[p['source']][1]
                        F2, L2 = rows_of(tune, p['cut'], R2)
                        place = F2 if p['reset'] else (Lr + 1) % R2
                        fo.place = place if F2 <= place <= L2 else F2
                        fo.src, fo.crun, fo.using = p['source'], p['cut'], p['using']
                        if '4' not in RULES and not (p['b6'] and p['reset']):
                            fo.N, fo.sel = p['count'], p['select']
                            fo.next = None
                        elif p['b6']:
                            fo.N, fo.sel = p['count'], p['select']
                            fo.next = when + fo.T()
                        else:
                            old = fo.N
                            fo.N, fo.sel = p['count'], p['select']
                            fo.next = when + P[fo.sel] * (old or 256)
                        fo.pending = None
                        fo.moved = True
                        perf = when
                    elif tune.sources[fo.src][2] < tune.sources[fo.src][1]:
                        fo.place = loop_row(tune, fo)
                        fo.next = when + fo.T()
                    else:
                        fo.run, fo.next, fo.reloaded = False, None, True
                else:
                    fo.place += 1
                    fo.next = when + fo.T()
            elif fo.next is not None:
                fo.next = when + fo.T()
            if what == 'switch':
                rec = active[k]
                if rec is not None:
                    rec['end'] = ('performed', when)
                    rec['fol_t'] = perf
                    active[k] = None
            elif perf is not None and active[k] is not None:
                active[k]['fol_wrong'] = perf
    n = len(reads)
    for rec in recs:
        end = rec.get('end')
        if end and end[0] == 'performed':
            tp = end[1]
            k = round(tp / L)
            rec['frame'] = math.floor(tp / L) + 1
            rec['d'] = round(abs(tp - k * L))
            rec['near'] = k
            rec['near_reads'] = sorted({x for x, e, _ in (reads[k] if k < n else ()) if e == rec['e']})
            nxt = [j for j in range(rec['frame'], n) if any(e == rec['e'] for _, e, _ in reads[j])]
            rec['next_read'] = nxt[0] if nxt else None
            rec['ok'] = rec.get('fol_t') is not None and abs(rec['fol_t'] - tp) <= 1
    import bisect
    def nearest(times, t0):
        i = bisect.bisect_left(times, t0)
        c = [abs(x - t0) for x in times[max(0, i - 1):i + 1]]
        return round(min(c)) if c else None
    xs = []
    for kind, e, f, a, b, rname in xreads:
        d = nearest(halts[e] if kind == 'counts' else moves[e], f * L)
        xs.append(dict(kind=kind, e=e, f=f, a=a, b=b, c=a != b, d=d, routine=rname))
    both = 0
    for rec in recs:
        end = rec.get('end')
        if end and end[0] == 'performed':
            fr = math.floor(end[1] / L)
            both += any(fr == math.floor(h / L) and h > end[1] for h in halts[rec['e']])
    import builtins
    builtins.BOTH = both
    builtins.HALTS = sum(map(len, halts))
    return tune, n, recs, fol, G, L, xs

if __name__ == '__main__':
    frames = int(sys.argv[1])
    for p in sys.argv[2:]:
        name = os.path.basename(p)
        try:
            r = run(p, frames)
        except Exception as ex:
            import traceback; traceback.print_exc()
            print(json.dumps(dict(name=name, error=repr(ex)[:200])), flush=True)
            continue
        if r is None:
            print(json.dumps(dict(name=name, error='init -1')), flush=True)
            continue
        tune, n, recs, fol, G, L, xs = r
        by = {}
        for x in xs:
            b = by.setdefault(x['kind'], dict(reads=0, differ=0, unknown=0, dmin=None, near=0))
            b['reads'] += 1
            b['differ'] += x['c'] and x['b'] is not None
            b['unknown'] += x['b'] is None
            if x['d'] is not None:
                if b['dmin'] is None or x['d'] < b['dmin']:
                    b['dmin'] = x['d']
                b['near'] += x['d'] <= G
        print(json.dumps(dict(name=name, effects='%02X' % tune.effects, R=tune.R, RR=tune.RR,
                              frames=n, G=G, L=L, lost=[x.lost for x in fol], exact=by, both=__import__('builtins').BOTH, halts=__import__('builtins').HALTS,
                              wrong=[x for x in xs if x['c']][:6], starts=recs),
                         default=str), flush=True)
