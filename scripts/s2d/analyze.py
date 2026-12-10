"""The two runs of forced.py compared frame by frame. Usage:
analyze.py in.pickle [name]. Per tune: the reads where following differs
(run A) and the reads forced (run B); the episodes, each from a frame
whose writes differ to the end of the frame after which the two machines
and their timers are the same again; per episode the differing frames, and
per frame the chip and MFP writes that differ."""
import sys, pickle, collections, json

REG = ['R0 A fine', 'R1 A coarse', 'R2 B fine', 'R3 B coarse', 'R4 C fine', 'R5 C coarse',
       'R6 noise', 'R7 mixer', 'R8 A vol', 'R9 B vol', 'R10 C vol', 'R11 env fine',
       'R12 env coarse', 'R13 shape', 'R14', 'R15']


def ranges(xs):
    out = []
    for x in xs:
        if out and out[-1][1] == x - 1:
            out[-1][1] = x
        else:
            out.append([x, x])
    return [(p, q) for p, q in out]


def episodes(a, b):
    n = min(a['frames'], b['frames'])
    diff = [f for f in range(n) if a['events'][f] != b['events'][f]]
    m = min(len(a['digests']), len(b['digests']))
    same = [a['digests'][f] == b['digests'][f] for f in range(m)]
    eps = []
    f = 0
    while True:
        starts = [x for x in diff if x >= f]
        # a state that differs before any write differs starts an episode too
        quiet = [x for x in range(f, m) if not same[x]]
        if not starts and not quiet:
            break
        f0 = min(starts[0] if starts else m, quiet[0] if quiet else m)
        conv = next((x for x in range(f0, m) if same[x]), None)
        f1 = conv if conv is not None else n - 1
        writes = [x for x in diff if f0 <= x <= f1]
        eps.append(dict(first=f0, conv=conv, writes=writes))
        if conv is None:
            break
        f = conv + 1
    return eps


def frame_diff(a, b, f):
    """What differs in frame f: the play call's chip and MFP writes, the
    ticks by effect, and the chip writes of the ticks by register."""
    out = {}
    pa, pb = a['events'][f][0], b['events'][f][0]
    if pa[3] != pb[3]:
        out['play psg'] = (pa[3], pb[3])
    if pa[4] != pb[4]:
        out['play mfp'] = ([(hex(r)[-2:], v) for r, v in pa[4]], [(hex(r)[-2:], v) for r, v in pb[4]])
    ta = [x for x in a['events'][f][1:]]
    tb = [x for x in b['events'][f][1:]]
    ca = collections.Counter(x[1] for x in ta)
    cb = collections.Counter(x[1] for x in tb)
    if ca != cb:
        out['ticks'] = (dict(ca), dict(cb))
    wa = collections.defaultdict(list)
    wb = collections.defaultdict(list)
    for x in ta:
        for r, v in x[3]:
            wa[r].append(v)
    for x in tb:
        for r, v in x[3]:
            wb[r].append(v)
    regs = {}
    for r in sorted(set(wa) | set(wb)):
        if wa[r] != wb[r]:
            regs[r] = (len(wa[r]), sorted(set(wa[r])), len(wb[r]), sorted(set(wb[r])))
    if regs:
        out['tick psg'] = regs
    ma = [(round(x[2] - f * a['L']), x[1], x[4]) for x in ta if x[4]]
    mb = [(round(x[2] - f * b['L']), x[1], x[4]) for x in tb if x[4]]
    if [m[1:] for m in ma] != [m[1:] for m in mb]:
        out['tick mfp'] = (len(ma), len(mb))
    if not out and a['events'][f] != b['events'][f]:
        # the same writes at other times
        out['times'] = [(round(x[2] - f * a['L']), round(y[2] - f * b['L']), x[1])
                        for x, y in zip(ta, tb) if x[2] != y[2]][:4]
    return out


def main():
    d = pickle.load(open(sys.argv[1], 'rb'))
    only = sys.argv[2] if len(sys.argv) > 2 else None
    for name, (a, b) in d.items():
        if only and only not in name:
            continue
        print('== %s  R %d RR %d effects %02X rate %d frames %d/%d' % (
            name, a['R'], a['RR'], a['effects'], a['rate'], a['frames'], b['frames']))
        ca = collections.Counter((x['kind'], x['routine'], x['e']) for x in a['reads']
                                 if x['a'] != x['b'] and x['kind'] != 'rmw')
        fa = sorted({x['f'] for x in a['reads'] if x['a'] != x['b'] and x['kind'] != 'rmw'})
        print('  run A, reads where following differs:', dict(ca))
        print('    at frames', ranges(fa)[:12], '...' if len(fa) > 12 else '')
        cb = collections.Counter((x['kind'], x['routine'], x['e']) for x in b['reads'] if x['forced'])
        print('  run B, reads forced:', dict(cb))
        eps = episodes(a, b)
        print('  episodes: %d' % len(eps))
        shown = 0
        sigs = collections.Counter()
        for ep in eps:
            sig = tuple(x - ep['first'] for x in ep['writes']), (ep['conv'] - ep['first']) if ep['conv'] is not None else None
            sigs[sig] += 1
        print('  episode shapes (frames with differing writes, from the first; frames to the same state): %r' % (
            [(list(ranges(list(s[0]))), s[1], n) for s, n in sigs.most_common(6)]))
        for ep in eps[:int(sys.argv[3]) if len(sys.argv) > 3 else 2]:
            print('  episode at %d, writes differ in %s, state the same after frame %s' % (
                ep['first'], ranges(ep['writes']), ep['conv']))
            for f in ep['writes'][:6]:
                print('    frame %d: %s' % (f, frame_diff(a, b, f)))


if __name__ == '__main__':
    main()
