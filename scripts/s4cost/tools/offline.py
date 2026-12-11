"""offline.py -split [-map] TUNE...: for each frame of -split (BUFFERED_FRAMES),
the advance's cycles in four parts: A, the deferred start's and the
refollow's arithmetic on the tune's data alone; B, the arithmetic on a
runtime value (L, the live timer phase, the running place); P, the pass's
scan (ymxr_mfol, ymxr_mscan less its refollow); O, the rest. Then the
-split figures with A replaced by constants the tools write (S1), and with
the event's pass removed and B moved to the arming or recut frame (S2).
LST (env) the listing of the core, BIN (env) its bytes. PCREL only."""
import sys, os, re, tempfile, collections
C = '/private/tmp/claude-504/s/030295990810/scratchpad/s4cost'
TREE = os.environ.get('TREE', C + '/tree')
os.environ['TMPDIR'] = C + '/tmp'
tempfile.tempdir = C + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
sys.path.insert(0, TREE + '/68k/test/emu')
os.chdir(TREE + '/68k/test/emu')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
LOAD = int(os.environ.get('LOAD', '100'))  # reading the tools' constants, per event

def listing(path):
    rows, rout, pend = [], None, []
    for line in open(path, errors='replace'):
        m = re.match(r'\s*(?:\d+\s+)?([0-9A-F]{8}\s+)?(?:[0-9A-Fx]{4,}\s+)?(?:[@-]\s+)?(.*)$', line)
        text = m.group(2)
        lab = re.match(r'(ymxr_\w+):', text)
        if lab: rout = lab.group(1)
        if not m.group(1):
            if re.match(r'[.\w]+:', text): pend.append(text)
            continue
        addr = int(m.group(1), 16)
        for x in pend: rows.append((addr, rout, x))
        pend = []
        rows.append((addr, rout, text))
    return rows

def find(rows, rout, pat, nxt=False):
    for i, (a, r, x) in enumerate(rows):
        if r == rout and re.search(pat, x):
            return rows[i + 1][0] if nxt else a
    raise SystemExit("marker not found: %s %s" % (rout, pat))

def markers(rows):
    mk = {}
    def at(rout, pat, ph, nxt=False): mk[find(rows, rout, pat, nxt)] = ph
    names = set(r for _, r, _ in rows)
    if 'ymxr_mpf' in names:
        at('ymxr_mpf', r'^ymxr_mpf:', 'B')
        at('ymxr_mpf', r'^\.on:', 'A')
        at('ymxr_mpf', r'subq\.l\s+#1,d4\s+; a$', 'B')
        at('ymxr_mpf', r'bsr\.w\s+ymxr_mend', 'A')
        at('ymxr_mpf', r'bsr\.w\s+ymxr_mend', 'B', True)
        at('ymxr_mpf', r'add\.l\s+a1,d3\s+; E \+ 1', 'A')
        at('ymxr_mpf', r'neg\.l\s+d0\s+; D$', 'B')
        at('ymxr_mpf', r'mulu\s+d5,d3\s+; P$', 'A')
        at('ymxr_mpf', r'mulu\s+d5,d3\s+; P$', 'B', True)
        at('ymxr_mpfs', r'^ymxr_mpfs:', 'B')
        at('ymxr_mperf', r'^ymxr_mperf:', 'B')
        at('ymxr_mperf', r'^\.on:', 'A')
        at('ymxr_mperf', r'^\.count:', 'B')
        at('ymxr_mperf', r'btst\s+#6,FX_ACTL', 'A')
        at('ymxr_mperf', r'add\.l\s+d4,d3$', 'B')
        at('ymxr_mperf', r'^\.reset:', 'B')
        at('ymxr_mperf', r"mulu\s+d1,d0\s+; T'", 'A')
        at('ymxr_mperf', r'^\.t:', 'B')
    if 'ymxr_mscan' in names:
        at('ymxr_mscan', r'^\.start:', 'F')
        try:
            at('ymxr_mscan', r'^\.re:', 'A')
            at('ymxr_mscan', r'^\.q0:', 'B')
            at('ymxr_mscan', r'bsr\.w\s+ymxr_xrows', 'A')
            at('ymxr_mscan', r'bsr\.w\s+ymxr_xrows', 'B', True)
        except SystemExit:
            pass
    return mk

def mine(names):
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="offline")
    rows_l = listing(os.environ['LST'])
    mk = markers(rows_l)
    for path in names:
        pair = t.buffered_pair(path, work, plain, buffered, 1)
        if isinstance(pair, str):
            print(path, pair); continue
        _, one, other = pair
        if open(os.environ['BIN'], 'rb').read() != bytes(other.code)[:os.path.getsize(os.environ['BIN'])]:
            print(os.path.basename(path), "the listing's core differs from the rig's"); continue
        syms = other.symbols
        def addr(k): return syms[k]
        model = {k for k in syms if k in ('ymxr_mpf', 'ymxr_mpfs', 'ymxr_mperf', 'ymxr_mend', 'ymxr_mq',
                 'ymxr_rem', 'ymxr_mmul', 'ymxr_mtimes', 'ymxr_mrows', 'ymxr_mone', 'ymxr_mfq',
                 'ymxr_xrows', 'ymxr_mlater')}
        labs = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith('ymxr_')
                      and 0 <= v < len(other.code))
        region = {}
        for i, (v, k) in enumerate(labs):
            end = labs[i + 1][0] if i + 1 < len(labs) else len(other.code)
            for x in range(v, end, 2):
                region.setdefault(x, k)
        re_lo = next((a for a, ph in mk.items() if ph == 'A' and region.get(a) == 'ymxr_mscan'), None)
        re_hi = syms.get('ymxr_mfq')
        counter = None
        state = {'ph': 'F', 'on': False}
        acc = collections.Counter()
        ev = collections.Counter()
        entry = {syms.get('ymxr_mpf'): 'mpf', syms.get('ymxr_mperf'): 'mperf', re_lo: 're'}
        counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
        counters[0].attach(one)
        counters[1].attach(other)
        counter = counters[1].counter
        inner = counter._settle
        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if not state['on'] or pending is None: return
            pc = pending[0] - t.CODE
            c = counter.cycles - before
            if pc in mk: state['ph'] = mk[pc]
            if pc in entry: ev[entry[pc]] += 1
            r = region.get(pc & ~1)
            if r in ('ymxr_mfol', 'ymxr_mscan') and not (re_lo is not None and re_lo <= pc < re_hi):
                acc['P'] += c
            elif r in model or r == 'ymxr_mscan':
                acc[state['ph']] += c
            else:
                acc['O'] += c
        counter._settle = settle
        def spent(c, m, call):
            c._settle(None); before = c.cycles
            d0 = m.call(call, a0=t.BUFFERED_WS); c._settle(None)
            return d0, c.cycles - before
        fr = []
        for f in range(t.BUFFERED_FRAMES):
            acc.clear(); ev.clear(); state['on'] = True; state['ph'] = 'F'
            _, a = spent(counters[1], other, "advance")
            state['on'] = False
            d0, p = spent(counters[0], one, "play")
            _, b = spent(counters[1], other, "play")
            if d0 == 0xFFFFFFFF: break
            fr.append([a, b, p, dict(acc), dict(ev)])
        n = len(fr)
        pavg = sum(r[2] for r in fr) / n; pmax = max(r[2] for r in fr)
        def figures(adv):
            both = [adv[i] + fr[i][1] for i in range(n)]
            return sum(both) / n - pavg, max(both) - pmax
        s0 = [r[0] for r in fr]
        s1 = list(s0); s2 = list(s0)
        tot = collections.Counter(); evs = collections.Counter()
        for i, (a, b, p, acc_, ev_) in enumerate(fr):
            tot.update(acc_); evs.update(ev_)
            nev = ev_.get('mpf', 0) + ev_.get('mperf', 0) + ev_.get('re', 0)
            if not nev: continue
            A, B, P = acc_.get('A', 0), acc_.get('B', 0), acc_.get('P', 0)
            s1[i] += LOAD * nev - A
            s2[i] += LOAD * nev - A
            moved = 0
            only = acc_.get('F', 0) == 0
            if ev_.get('re') and not ev_.get('mpf') and not ev_.get('mperf') and only and i:
                s2[i] -= P + B + LOAD * nev; moved = B + LOAD * nev
            elif ev_.get('mpf') and not ev_.get('mperf') and only and i:
                s2[i] -= P + B + LOAD * nev; moved = B + LOAD * nev
            if moved: s2[i - 1] += moved
        name = os.path.basename(path)[:34]
        f0, f1, f2 = figures(s0), figures(s1), figures(s2)
        print("%-34s plain %4.0f %4d | S0 %4.0f %4d | S1 %4.0f %4d | S2 %4.0f %4d | bound %4.0f %4.0f | A %d B %d P %d events %s"
              % (name, pavg, pmax, f0[0], f0[1], f1[0], f1[1], f2[0], f2[1], 398 + 0.25 * pavg,
                 398 + 0.40 * pmax, tot['A'], tot['B'], tot['P'], dict(evs)), flush=True)
    return "done"
t.split_runs = mine
t.main()
