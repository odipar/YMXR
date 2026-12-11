"""Following's cycles frame by frame: usage fprof.py frames tune [csv]
(ABS=1, MAP=1, TREE). Per frame: the plain call, the advance and the play
call; of the advance the per-frame test (ymxr_bhead and the branch), the
pass (ymxr_bmodel, ymxr_mfol to ymxr_minit), the start's bookkeeping (each
instruction of the emitters that writes a model field: lines with FX_MARK,
WS_LEFT, WS_NEXT, FX_FHALT, FX_FROM or a model call, outside the pass), and
the hits of the pass's labels. Prints a summary by kind of frame."""
import sys, re, collections, subprocess
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]

# the listing of the same build, for the addresses of each line
lst = os.path.join(D, 'lst', 'fprof-%d.lst' % os.getpid())
os.makedirs(os.path.dirname(lst), exist_ok=True)
r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + defs + [t.BUF_ON,
                    '-o', lst + '.bin', TREE + '/68k/YMXR.S'], capture_output=True)
assert r.returncode == 0, r.stdout
assert open(lst + '.bin', 'rb').read() == buffered[0]
lines = []
for line in open(lst, errors='replace'):
    m = re.match(r'^\s*(\d+\s+)?([0-9A-F]{8})\s+([0-9A-Fx]+)\s+[@\-]?\s?(.*)$', line)
    if m:
        lines.append((int(m.group(2), 16), m.group(4).rstrip()))
os.remove(lst); os.remove(lst + '.bin')
lo, hi = sym['ymxr_mfol'], sym['ymxr_minit']
# the labels of the pass, glob.local, by address
labels = {}
glob = ''
for a, src in lines:
    lm = re.match(r'^\s*([A-Za-z_.][\w.~]*):', src)
    if lm:
        n = lm.group(1)
        if not n.startswith('.'):
            glob = n
        elif glob.startswith('ymxr_m') or glob.startswith('ymxr_f'):
            labels[a] = glob + n
        if not n.startswith('.') and (n.startswith('ymxr_m') or n.startswith('ymxr_f')):
            labels[a] = n
# extra points: the line after `bpl .on` in ymxr_mfol (a start's record)
for i, (a, src) in enumerate(lines):
    if lo <= a < hi and 'clr.b   FX_MARK(a2)' in src and 'a start' in src:
        labels[a] = 'ymxr_mfol.mark'
book = set()
pat = re.compile(r'FX_MARK\(a3\)|WS_LEFT\(a0\)|WS_NEXT\(a0\)|FX_FHALT\(a3\)|FX_FROM\(a3\)|ymxr_mstart|ymxr_mend|ymxr_mf\w*')
for a, src in lines:
    if (a < lo or a >= hi) and pat.search(src.split(';')[0]) and a != sym['ymxr_bhead'] and \
            a != sym['ymxr_bmodel'] and not src.lstrip().startswith('dc'):
        book.add(t.CODE + a)
test = {t.CODE + sym['ymxr_bhead'], t.CODE + sym['ymxr_bhead'] + 4}
passr = (t.CODE + lo, t.CODE + hi)
bmodel = t.CODE + sym['ymxr_bmodel']
labs = {t.CODE + a: n for a, n in labels.items() if lo <= a < hi or n.startswith('ymxr_m')}
_, one, other = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
cb = t.CyclesOn(test_dtx); cb.attach(other)
cp = t.CyclesOn(test_dtx); cp.attach(one)
counter = cb.counter
inner = counter._settle
st = {'test': 0, 'pass': 0, 'book': 0, 'hits': collections.Counter()}
def settle(next_pc):
    pending = counter.pending
    before = counter.cycles
    inner(next_pc)
    if pending is None:
        return
    pc = pending[0]
    c = counter.cycles - before
    if pc in test:
        st['test'] += c
    elif passr[0] <= pc < passr[1] or pc == bmodel:
        st['pass'] += c
    elif pc in book:
        st['book'] += c
    if pc in labs:
        st['hits'][labs[pc]] += 1
counter._settle = settle
def spent(cc, m, call):
    cc._settle(None)
    b = cc.cycles
    d0 = m.call(call, a0=t.BUFFERED_WS)
    cc._settle(None)
    return d0, cc.cycles - b
rows = []
for f in range(frames):
    st['test'] = st['pass'] = st['book'] = 0; st['hits'].clear()
    _, adv = spent(cb, other, 'advance')
    tc, pc_, bk, h = st['test'], st['pass'], st['book'], dict(st['hits'])
    d0, pl = spent(cp, one, 'play')
    _, bp = spent(cb, other, 'play')
    if d0 == 0xFFFFFFFF:
        break
    rows.append((f, pl, adv, bp, tc, pc_, bk, h))
out = sys.argv[3] if len(sys.argv) > 3 else None
if out:
    with open(out, 'w') as fh:
        for r in rows:
            fh.write('%d,%d,%d,%d,%d,%d,%d,%s\n' % (r[:7] + (' '.join('%s=%d' % (k.replace('ymxr_', ''), v) for k, v in sorted(r[7].items())),)))
n = len(rows)
kinds = collections.defaultdict(list)
for r in rows:
    h = r[7]
    if r[5] == 0:
        k = 'no pass'
    else:
        keep = ('mark', 'now', 'later', 'halt', 'off', 'scan', 'key', 'rlim', 'marker', 'mrows', 'mfq')
        parts = sorted('%s%s' % (n.replace('ymxr_', ''), '' if v == 1 else 'x%d' % v)
                       for n, v in h.items() if n.split('.')[-1] in keep or n in ('ymxr_mone', 'ymxr_mrows', 'ymxr_mfq'))
        k = 'pass ' + (' '.join(parts) if parts else 'nothing')
    kinds[k].append(r)
avg = lambda x: sum(x) / float(len(x)) if x else 0
print('frames %d: test %.1f pass %.1f book %.1f a frame (advance %.0f, play %.0f, plain %.0f)' % (
    n, avg([r[4] for r in rows]), avg([r[5] for r in rows]), avg([r[6] for r in rows]),
    avg([r[2] for r in rows]), avg([r[3] for r in rows]), avg([r[1] for r in rows])))
for k, v in sorted(kinds.items(), key=lambda x: -len(x[1])):
    print('  %-34s %4d frames: pass %.0f (least %d, most %d), book %.0f, test %.0f' % (
        k, len(v), avg([r[5] for r in v]), min(r[5] for r in v), max(r[5] for r in v),
        avg([r[6] for r in v]), avg([r[4] for r in v])))
tot = collections.Counter()
for r in rows:
    tot.update(r[7])
print('  hits:', ' '.join('%s=%d' % (k.replace('ymxr_', ''), v) for k, v in sorted(tot.items())))
F = int(os.environ.get('F', '398'))
P = [r[1] for r in rows]; B = [r[2] + r[3] for r in rows]
aa, am = F + 0.25 * avg(P), F + 0.4 * max(P)
print('margin avg %.0f most %.0f' % (aa - (avg(B) - avg(P)), am - (max(B) - max(P))))
