"""The buffered core of the tree (46309af) without a timer schedule, so it
runs following, against the plain core: each machine with its own Timers,
fed by its own MFP writes, the ticks fired on each as its timers fall due
(-ticked's loop, the advance once a frame). Usage: buffered.py out.pickle
tune...  Per tune and machine the events of each frame as forced.py
records them, and per frame the buffered core's first read of each
effect's select (TickModel.first) against the plain run's timer before
the play call."""
import sys, os, pickle, traceback
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *

builds = {}


def machine_run(m, timers, L, frames, advance=None):
    events = []
    timers.apply(m.mfp)
    modes = []
    for f in range(frames):
        if advance is not None:
            advance()
        modes.append(list(timers.mode))
        r = m.call('play', a0=t.BUFFERED_WS)
        frame = [('play', -1, f * L, list(m.psg), list(m.mfp))]
        if r == 0xFFFFFFFF:
            events.append(frame)
            break
        timers.apply(m.mfp)
        for k in timers.due(L):
            when = f * L + timers.now
            m.interrupt(t.TIMER[k]['vector'])
            frame.append(('tick', k, when, list(m.psg), list(m.mfp)))
            timers.apply(m.mfp)
        events.append(frame)
    return events, modes


def run(path, frames):
    file, bound, tune = info(path)
    mapped = bool(tune.effects & 0x20)
    t.MAP = mapped
    t.DEFINES[:] = [t.MAP_ON] if mapped else []
    if mapped not in builds:
        builds[mapped] = t.buffered_builds()
    plain, buffered = builds[mapped]
    pair = t.buffered_pair(path, WORK, plain, buffered, t.BUFFERED_AHEAD, loaded=bound)
    if isinstance(pair, str):
        return dict(error=pair)
    tune, one, other = pair
    L = t.MFP_CLOCK / tune.rate
    watch = t.Advances(other, buffered[1])
    model = t.TickModel(other, buffered[1], tune)
    timers_one = t.Timers.of_machine(one, tune.effects, t.claims_of(
        one, t.BUFFERED_WS, plain[1], tune.claim_list is not None))
    timers_other = t.Timers.of_machine(other, tune.effects, t.claims_of(
        other, t.BUFFERED_WS, buffered[1], tune.claim_list is not None))
    one.timers, other.timers = timers_one, timers_other
    name = os.path.basename(path)
    a, modes = machine_run(one, timers_one, L, frames)
    failed = []

    def advance():
        try:
            watch.advance(name)
        except AssertionError as ex:
            failed.append(str(ex)[:200])
    while True:
        try:
            if not watch.advance(name):
                break
        except AssertionError as ex:
            failed.append(str(ex)[:200])
            break
    b, _ = machine_run(other, timers_other, L, frames, advance)
    reads = []
    for f in range(min(len(modes), len(model.first))):
        for e in range(4):
            if not tune.effects & 1 << e:
                continue
            x = model.first[f][e]
            if x not in (None, 'w'):
                reads.append(dict(f=f, e=e, select=x & 7, a=bool(modes[f][e]), b=bool(x & 7)))
    return dict(name=name, R=tune.R, RR=tune.RR, rate=tune.rate, L=L, effects=tune.effects,
                plain=a, buffered=b, reads=reads, failed=failed[:3], empty=watch.empty,
                trk=[x for x in model.track], sched=model.sched)


if __name__ == '__main__':
    frames = int(os.environ.get('FRAMES', '1000'))
    out = {}
    for p in sys.argv[2:]:
        name = os.path.basename(p)
        try:
            r = run(p, frames)
        except Exception as ex:
            traceback.print_exc()
            r = dict(error=repr(ex)[:200])
        out[name] = r
        if 'error' in r:
            print('%-60s %s' % (name[:60], r['error']), flush=True)
            continue
        n = min(len(r['plain']), len(r['buffered']))
        diff = [f for f in range(n) if r['plain'][f] != r['buffered'][f]]
        wrong = [x for x in r['reads'] if x['a'] != x['b']]
        print('%-60s frames %d/%d, reads %d, wrong %d, frames differ %d %s %s' % (
            name[:60], len(r['plain']), len(r['buffered']), len(r['reads']), len(wrong),
            len(diff), diff[:8], r['failed']), flush=True)
    with open(sys.argv[1], 'wb') as fh:
        pickle.dump(out, fh)
