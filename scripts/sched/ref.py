"""The reference of the schedule's parity test: each tune played on the
plain core of the #473 branch under the rig's Timers, as exact.py plays
it, and per frame the halts of each effect's timer, the restarts at a
play call and the control-register reads of the play call. Usage:
ref.py frames tune...; one JSON line a tune. frames 0 plays the first
pass and one pass of the loop, R + (R - RR) frames.

The binder is the Go ymxr-bind of the branch (BIND), so no Java tool
runs."""
import bisect, json, os, re, subprocess, sys

D = '/private/tmp/claude-504/s/030295990810/scratchpad/sched'
os.environ['TMPDIR'] = D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
argv = sys.argv
sys.argv = ['x']
sys.path.insert(0, D + '/b473/68k/test/emu')
import test_ymxr as t
sys.argv = argv
t.DTX_WRITE = os.environ['DTX_WRITE']
from unicorn import UC_HOOK_MEM_READ, UC_HOOK_MEM_WRITE, UC_HOOK_CODE

BIND = D + '/bin/ymxr-bind'
WORK = D + '/work'


def bind(file, work):
    r = subprocess.run([BIND, '-silent'], input=file, capture_output=True)
    if r.returncode != 0:
        return None
    return r.stdout


t.bind = bind

CTRL = {0xFFFFFA19: [0], 0xFFFFFA1B: [2], 0xFFFFFA1D: [1, 3]}
SHIFT = [0, 0, 0, 4]
RMW = re.compile(r'_(r?stop|sel)$')
DIGIT = re.compile(r'^ymxr_[a-z]+(\d)_')
cores = {}
# a tune past a displacement's reach plays on the core of absolute
# addresses, YMXR_PCREL=0, as exact.py plays it
ABS = os.environ.get('ABS') == '1'
if ABS:
    t.PCREL = False


def core(eff):
    k = t.needs(eff)
    if k not in cores:
        code, sym = t.build(t.switched(['-dYMXR_PCREL=0'] if ABS else [], defer=k[0],
                                       lookup=k[1]))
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
    return labels[k][1] if k >= 0 else hex(off)


def run(path, frames):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return None
    tune = t.Tune(bound, WORK)
    code, sym, labels, addrs, heads = core(tune.effects)
    m = t.Machine(code, sym, bound)
    if m.call('init', a0=t.FILE, a1=t.WORK + 0x100) != 0:
        return None
    L = t.MFP_CLOCK / tune.rate
    if frames == 0:
        frames = tune.R + (tune.R - tune.RR)
    st = dict(on=False, j=-1, reads=[])

    def hcode(mu, address, size, data):
        if st['on']:
            st['j'] = heads[address]
    for a in heads:
        m.mu.hook_add(UC_HOOK_CODE, hcode, begin=a, end=a)

    def rd(mu, access, address, size, value, data):
        if not st['on'] or address not in CTRL:
            return
        pc = mu.reg_read(t.UC_M68K_REG_PC)
        if not t.CODE <= pc < t.CODE + len(code):
            return
        st['reads'].append((label(labels, addrs, pc - t.CODE), address,
                            bytes(mu.mem_read(address, 1))[0], st['j']))
    m.mu.hook_add(UC_HOOK_MEM_READ, rd, begin=0xFFFFFA19, end=0xFFFFFA1D)
    timers = t.Timers.of_machine(m, tune.effects, t.claims_of(
        m, t.WORK + 0x100, sym, tune.claim_list is not None))
    timers.apply(m.mfp)
    halts, restarts, reads, ticks = [], [], [], [0, 0, 0, 0]
    played = 0
    for f in range(frames):
        st.update(on=True, j=-1, reads=[])
        r = m.call('play', a0=t.WORK + 0x100)
        st['on'] = False
        if r == 0xFFFFFFFF:
            break
        played += 1
        before = list(timers.restarts)
        timers.apply(m.mfp)
        for e in range(4):
            if timers.restarts[e] != before[e]:
                restarts.append([f, e])
        for rname, a, v, j in st['reads']:
            if RMW.search(rname):
                continue
            d = DIGIT.match(rname)
            own = int(d.group(1)) if d else None
            for e in CTRL[a]:
                if not tune.effects & 1 << e or own is not None and own != e:
                    continue
                reads.append([f, e, rname, int(bool((v >> SHIFT[e]) & 7))])
        for k in timers.due(L):
            when = timers.now
            ticks[k] += 1
            m.interrupt(t.TIMER[k]['vector'])
            mode = list(timers.mode)
            timers.apply(m.mfp)
            for e in range(4):
                if mode[e] and not timers.mode[e]:
                    halts.append([f, e, when])
    return dict(name=os.path.basename(path), rate=tune.rate, R=tune.R, RR=tune.RR,
                effects=tune.effects, frames=played, ticks=ticks, halts=halts,
                restarts=restarts, reads=reads)


if __name__ == '__main__':
    frames = int(sys.argv[1])
    for p in sys.argv[2:]:
        try:
            r = run(p, frames)
        except Exception as ex:
            r = dict(name=os.path.basename(p), error=repr(ex)[:200])
        print(json.dumps(r if r is not None else dict(name=os.path.basename(p), error='bind or init')),
              flush=True)
