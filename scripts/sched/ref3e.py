"""The reference of the verdict: each tune on the plain core and on the
buffered core of pass 3e (46309af), without a model block, so the
buffered core runs following, under the rig's timers (schedule_run).
Usage: ref3e.py tune...; one JSON line a tune: per frame the selects of
the buffered core's records at the head of the advance (following's
answers), the frame code's first access to each ("r", "w" or None), the
rig's timers' modes before the play call, and wrong_reads, the rig's
verdict. The plain and the buffered core with the lookup in (-map) for a
tune that maps a value. The first pass and one pass of the loop."""
import json, os, subprocess, sys

D = '/private/tmp/claude-504/s/030295990810/scratchpad/sched'
os.environ['TMPDIR'] = D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
argv = sys.argv
sys.argv = ['x']
sys.path.insert(0, D + '/b3e/68k/test/emu')
import test_ymxr as t
sys.argv = argv
t.DTX_WRITE = os.environ['DTX_WRITE']

BIND = D + '/bin/ymxr-bind-3e'
WORK = D + '/work'


def bind(file, work):
    r = subprocess.run([BIND, '-silent'], input=file, capture_output=True)
    return r.stdout if r.returncode == 0 else None


t.bind = bind
builds = {}
# a tune past a displacement's reach plays on the cores of absolute
# addresses, YMXR_PCREL=0
ABS = os.environ.get('ABS') == '1'
if ABS:
    t.PCREL = False


def run(path):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return dict(error='bind')
    tune = t.Tune(bound, WORK)
    mapped = bool(tune.effects & 0x20)
    t.MAP = mapped
    defer = os.environ.get('DEFER') == '1'
    t.DEFINES[:] = (([t.MAP_ON] if mapped else []) + ([t.DEFER_ON] if defer else [])
                    + (['-dYMXR_PCREL=0'] if ABS else []))
    if (mapped, defer) not in builds:
        builds[(mapped, defer)] = t.buffered_builds()
    plain, buffered = builds[(mapped, defer)]
    frames = tune.R + (tune.R - tune.RR)
    later = [t.BUFFERED_LATER[b - 4] for b in range(4, 8)
             if tune.effects & 1 << b and not (b == 5 and mapped)]
    if later:
        return dict(error='later: ' + ', '.join(later))
    r = t.schedule_run(path, WORK, plain, buffered, bound, frames)
    if isinstance(r, str):
        return dict(error=r)
    return dict(rate=tune.rate, R=tune.R, RR=tune.RR, effects=tune.effects,
                frames=len(r['modes']), heads=r['heads'], first=r['first'],
                modes=r['modes'], wrong=t.wrong_reads(r, tune.effects))


if __name__ == '__main__':
    for p in sys.argv[1:]:
        try:
            out = run(p)
        except Exception as ex:
            out = dict(error=repr(ex)[:200])
        out['name'] = os.path.basename(p)
        print(json.dumps(out), flush=True)
