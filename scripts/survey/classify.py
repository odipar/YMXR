"""The case of each tune by ymxr_mscan's rule (68k/player/buffer.S), out of
its rows: usage classify.py SET tune...  (SET a label; MAPPED as the only
tune reads the rig's mapped_tunes). One JSON line a tune."""
import sys, json, collections
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/survey/tools')
from common import *

def classify(tune):
    eff = tune.effects
    run = eff & 0x0F
    once = {n for n, s in enumerate(tune.sources) if s and s[2] == s[1]}
    tracked = 0; last_once = 0; second = 0; starts_once = 0
    why = collections.Counter()
    kinds = collections.Counter()
    deferred = 0
    def read(row, where):
        nonlocal tracked, last_once, second, starts_once, deferred
        for e in range(4):
            if not run & 1 << e:
                continue
            c = 14 + 4 * e
            src, ctl, cnt = row[c + 1], row[c + 2], row[c + 3]
            if ctl & 0x88 == 0x88:
                deferred += 1
            if src & 0x80:
                m = src & 0x7F
                if m == 0:
                    continue
                second &= ~(1 << e)
                if m in once:
                    last_once |= 1 << e
                    starts_once |= 1 << e
                    k = 'reset+b5' if ctl & 0xE0 == 0xE0 else ('unset' if not ctl & 0x80 else 'ctl%02X' % (ctl & 0xE0))
                    kinds[k] += 1
                    if ctl & 0xE0 != 0xE0:
                        tracked |= 1 << e
                        why['start ' + k] += 1
                else:
                    last_once &= ~(1 << e)
            elif last_once & 1 << e:
                if ctl & 0x80:
                    tracked |= 1 << e
                    why['control without start'] += 1
                elif cnt:
                    tracked |= 1 << e
                    why['count without start'] += 1
    rows = tune.rows
    if once:
        for k in range(tune.R):
            read(rows[k], 1)
        second = last_once & ~tracked & 0x0F
        k = tune.RR
        while k < tune.R and second & ~tracked & 0x0F:
            read(rows[k], 2)
            k += 1
    case = 'T' if tracked else ('F' if starts_once else 'N')
    return dict(case=case, tracked=tracked, starts_once=starts_once, why=dict(why),
                kinds=dict(kinds), once=len(once), deferred_rows=deferred)

def one(name, path_or_file, label):
    if isinstance(path_or_file, bytes):
        file = path_or_file
    else:
        file, _ = t.convert(path_or_file, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return dict(set=label, name=name, error='binder rejects')
    tune = t.Tune(bound, WORK)
    eff = tune.effects
    d = dict(set=label, name=name, version=tune.version, rate=tune.rate, R=tune.R, RR=tune.RR,
             effects='%02X' % eff, sources=len(tune.sources) - 1,
             later=[n for b, n in ((4, 'deferred'), (6, 'cut'), (7, 'copy')) if eff & 1 << b]
             + (['sync'] if tune.syncs else []),
             lookup=bool(eff & 0x20))
    d.update(classify(tune))
    return d

if __name__ == '__main__':
    label = sys.argv[1]
    if sys.argv[2:] == ['MAPPED']:
        items = [(title, f) for title, f, kinds in t.mapped_tunes()]
    else:
        items = [(os.path.basename(p), p) for p in sys.argv[2:]]
    for name, x in items:
        try:
            d = one(name, x, label)
        except Exception as e:
            d = dict(set=label, name=name, error=str(e)[:120])
        print(json.dumps(d), flush=True)
