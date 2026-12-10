"""The figures of every song out of out/: one line a song."""
import json, os, re, glob, sys
D = '/private/tmp/claude-504/s/030295990810/scratchpad/rhyme'
O = D + '/out'
cls = {}
for line in open(O + '/classify.jsonl'):
    d = json.loads(line)
    cls[d['name'][:-5]] = d
ex = {}
for f in glob.glob(O + '/exact/*.jsonl'):
    for line in open(f):
        d = json.loads(line)
        ex[d['name'][:-5]] = d
def read(path):
    return open(path).read() if os.path.exists(path) else ''
for name in sorted(cls):
    c = cls[name]
    feats = c['later'] + (['lookup'] if c['lookup'] else [])
    e = ex.get(name)
    if e is None:
        exs = 'no exact run'
    elif 'error' in e:
        exs = 'error ' + e['error']
    else:
        r = e['reads']
        def g(k, f):
            return r.get(k, {}).get(f, 0)
        dm = [r[k]['dmin'] for k in ('counts', 'vector') if r.get(k, {}).get('dmin')]
        dm = min(dm) if dm else None
        exs = 'frames %d halts %d | counts %d differ %d halted %d | vector %d differ %d | place %d differ %d | dmin %s' % (
            e['frames'], e['halts'], g('counts', 'reads'), g('counts', 'differ'), g('counts', 'halted'),
            g('vector', 'reads'), g('vector', 'differ'), g('place', 'reads'), g('place', 'differ'),
            dm[:2] if dm else '-')
    print('%-24s %s eff %s R %d RR %d %s | %s' % (name[:24], c['case'], c['effects'], c['R'], c['RR'], ','.join(feats) or '-', exs))
    k = re.sub('[^A-Za-z]', '', name)
    for tag, f in (('follow', 'prof-follow'), ('all', 'prof-all')):
        s = read('%s/cost/%s-%s.log' % (O, k, f))
        m = re.search(r'margin avg (-?\d+) most (-?\d+) \(allowed (\d+) (\d+)\)', s)
        m2 = re.search(r'model avg (\d+) most (\d+)', s)
        sch = re.search(r'schedule: (.*)', s)
        if m:
            print('    %-6s margin avg %s most %s (allowed %s %s), model avg %s most %s; schedule %s' % (
                tag, m.group(1), m.group(2), m.group(3), m.group(4), m2.group(1), m2.group(2), sch.group(1)[:200] if sch else '?'))
    for f in ('sizes', 'init', 'colcost'):
        s = read('%s/cost/%s-%s.log' % (O, k, f))
        for line in s.splitlines():
            if not line.startswith('exit') or 'exit 0' not in line:
                print('    %s: %s' % (f, line[:300]))
    for f in ('split-abs-whole', 'ticked-abs-whole', 'ticked-abs'):
        s = read('%s/rig/%s-%s.log' % (O, k, f))
        if s:
            last = [l for l in s.splitlines() if l.strip()]
            print('    %s: %s' % (f, ' / '.join(l[:600] for l in last[-3:])))
