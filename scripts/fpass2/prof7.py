"""Per-instruction cycles of the plain call, the advance and the play call
of one tune, by class of frame: usage prof7.py frames tune out.pickle
(ABS=1, MAP=1, CADENCE). A frame's class is the number of writer calls its
play call makes (starts) and whether the advance ran the model's pass.
Saves, for each class, the frames, and the cycles and hits per PC of each of
the three calls, and per frame the totals."""
import sys, pickle, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tools')
from common import *
t.PCREL = os.environ.get('ABS') != '1'
t.MOST_FRAMES = int(sys.argv[1])
t.SCHEDULE_ALL = os.environ.get('ALL') == '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
if os.environ.get('MAP') == '1':
    defs.append(t.MAP_ON)
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
sym = buffered[1]
writers = set()
for n in ('ymxr_pt', 'ymxr_pt0', 'ymxr_ps', 'ymxr_ps0', 'ymxr_pw', 'ymxr_pw0', 'ymxr_pone',
          'ymxr_pk', 'ymxr_pk0', 'ymxr_pl', 'ymxr_pl0'):
    if n in sym:
        writers.add(t.CODE + sym[n])
model = set(t.CODE + sym[n] for n in ('ymxr_mfol', 'ymxr_model') if n in sym)
pair = t.buffered_pair(sys.argv[2], WORK, plain, buffered, 1)
_, one, other = pair


def hooked(m):
    c = t.CyclesOn(test_dtx)
    c.attach(m)
    counter = c.counter
    inner = counter._settle
    per = collections.Counter()
    hits = collections.Counter()

    def settle(next_pc):
        pending = counter.pending
        before = counter.cycles
        inner(next_pc)
        if pending is not None:
            per[pending[0]] += counter.cycles - before
            hits[pending[0]] += 1
    counter._settle = settle
    return c, per, hits


cp, pp, hp = hooked(one)
cb, pb, hb = hooked(other)
classes = {}
frames = []
for f in range(int(sys.argv[1])):
    out = {}
    for name, c, per, hits, m, call in (('plain', cp, pp, hp, one, 'play'),
                                         ('adv', cb, pb, hb, other, 'advance'),
                                         ('play', cb, pb, hb, other, 'play')):
        per.clear(); hits.clear()
        c._settle(None)
        d0 = m.call(call, a0=t.BUFFERED_WS)
        c._settle(None)
        out[name] = (dict(per), dict(hits), d0)
    if out['plain'][2] == 0xFFFFFFFF:
        break
    starts = sum(out['play'][1].get(a, 0) for a in writers)
    passed = any(out['adv'][1].get(a, 0) for a in model)
    key = (starts, passed)
    k = classes.setdefault(key, {'n': 0, 'plain': collections.Counter(), 'adv': collections.Counter(),
                                 'play': collections.Counter(), 'hplain': collections.Counter(),
                                 'hadv': collections.Counter(), 'hplay': collections.Counter()})
    k['n'] += 1
    for name in ('plain', 'adv', 'play'):
        k[name].update(out[name][0])
        k['h' + name].update(out[name][1])
    frames.append((f, sum(out['plain'][0].values()), sum(out['adv'][0].values()),
                   sum(out['play'][0].values()), starts, passed))
pickle.dump({'classes': classes, 'frames': frames, 'code': t.CODE}, open(sys.argv[3], 'wb'))
print('frames', len(frames))
for key in sorted(classes):
    k = classes[key]
    n = k['n']
    print(key, n, 'plain %.0f adv %.0f play %.0f' % (sum(k['plain'].values()) / n,
                                                       sum(k['adv'].values()) / n, sum(k['play'].values()) / n))
