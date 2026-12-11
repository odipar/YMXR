"""iprof.py -split [-map] [-abs] TUNE: for the frames FR (env,
comma-separated; default the frame of the largest over), the advance's
cycles per instruction, annotated with the listing LST (env) where its
code matches, from the labels ROUT (env, comma-separated) to the next
global label; and per routine."""
import sys, os, tempfile, collections, re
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

def listing(path):
    at = {}
    for line in open(path, errors='replace'):
        m = re.match(r'\s*\d+\s+([0-9A-F]{8})\s+([0-9A-Fx]+)\s+(.*)$', line)
        if m:
            at.setdefault(int(m.group(1), 16), m.group(3).rstrip()[:110])
    return at

def mine(names):
    sys.path.insert(0, os.path.join(t.DTX_REPO, "68k", "test", "emu"))
    import test_dtx
    t.with_movep(test_dtx)
    plain, buffered = t.buffered_builds()
    work = tempfile.mkdtemp(prefix="iprof")
    for path in names:
        pair = t.buffered_pair(path, work, plain, buffered, 1)
        if isinstance(pair, str):
            print(path, pair); continue
        _, one, other = pair
        syms = other.symbols
        counters = (t.CyclesOn(test_dtx), t.CyclesOn(test_dtx))
        counters[0].attach(one)
        counters[1].attach(other)
        per = collections.Counter()
        on = [False]
        counter = counters[1].counter
        inner = counter._settle
        def settle(next_pc):
            pending = counter.pending
            before = counter.cycles
            inner(next_pc)
            if on[0] and pending is not None:
                per[pending[0] - t.CODE] += counter.cycles - before
                if pending[0] - t.CODE in PROBES:
                    mu = getattr(other, "mu", None) or getattr(other, "uc", None)
                    from unicorn.m68k_const import UC_M68K_REG_D0
                    print("probe %06X" % (pending[0] - t.CODE), " ".join("d%d=%08X" % (i, mu.reg_read(UC_M68K_REG_D0 + i)) for i in range(6)))
        counter._settle = settle
        def spent(c, m, call):
            c._settle(None); before = c.cycles
            d0 = m.call(call, a0=t.BUFFERED_WS); c._settle(None)
            return d0, c.cycles - before
        frames = [int(x) for x in os.environ.get('FR', '').split(',') if x]
        PROBES = set(int(x, 16) for x in os.environ.get('PROBE', '').split(',') if x)
        rows = []
        for f in range(max(frames) + 1 if frames else 300):
            on[0] = f in frames
            if on[0]:
                per.clear()
            _, a = spent(counters[1], other, "advance")
            on[0] = False
            d0, p = spent(counters[0], one, "play")
            _, b = spent(counters[1], other, "play")
            if d0 == 0xFFFFFFFF: break
            if f in frames:
                rows.append((f, a, b, p, dict(per)))
        lst = listing(os.environ['LST']) if os.environ.get('LST') else {}
        labs = sorted((v, k) for k, v in syms.items() if isinstance(v, int) and k.startswith('ymxr_')
                      and 0 < v < len(other.code) and k in syms.text)
        rout = os.environ.get('ROUT', '').split(',')
        for f, a, b, p, d in rows:
            print("frame %d: adv %d play %d plain %d over %d, counted %d" % (f, a, b, p, a + b - p, sum(d.values())))
            for name in rout:
                if name not in syms: continue
                lo = syms[name]
                hi = min([v for v, k in labs if v > lo] or [len(other.code)])
                tot = 0
                print("  == %s" % name)
                for addr in sorted(x for x in d if lo <= x < hi):
                    tot += d[addr]
                    print("   %06X %5d  %s" % (addr, d[addr], lst.get(addr, '')))
                print("  == %s total %d" % (name, tot))
    return "done"
t.split_runs = mine
t.main()
