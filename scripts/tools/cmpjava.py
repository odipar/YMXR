"""The Java model against the rig's dumps, frame by frame: the head's
select and mark and the first access of each frame, and the wrong list.
cmpjava.py dump.reads..."""
import os, subprocess, sys
sys.path.insert(0, '.')
from cmpfol import read_dump

W = '/Users/rapido/git/YMXR-473-work'
T = W + '/tools'
PLACES = [T + '/tree/doc/conformance/tunes', W + '/s4impl/fix', W + '/z2/tunes',
          W + '/rap/tunes/z', T + '/tmp/conv']
CP = T + '/proto/jclasses:' + T + '/tree/target/classes:' + open(T + '/proto/cp.txt').read().strip()


def source(name):
    for place in PLACES:
        if os.path.exists(os.path.join(place, name)):
            return os.path.join(place, name)
    if name.endswith('.ym'):
        out = os.path.join(T, 'tmp/conv', name)
        os.makedirs(os.path.dirname(out), exist_ok=True)
        ym = next(p for p in [T + '/tree/ym/test/' + name,
                              os.path.expanduser('~/git/jatari/data/ym_format/') + name]
                  if os.path.exists(p))
        with open(ym, 'rb') as f, open(out, 'wb') as o:
            subprocess.run([T + '/tree/bin/ym-to-ymxr', '-silent'], stdin=f, stdout=o, check=True)
        return out
    raise SystemExit('no tune file for ' + name)


for path in sys.argv[1:]:
    head, lines, wrong, pcs = read_dump(path)
    name = os.path.basename(path)[:-len('.reads')]
    tune = source(name)
    mapped = head.get('map', 1)
    defers = head.get('defer')
    if defers is None:
        import rigtune
        defers = 1 if rigtune.tune_of(path[:-len('.reads')] + '.tune').effects & 0x10 else 0
    runner = (['java', '-Dticked.trace=1', '-cp', CP, 'org.ymxr.RunTicked']
              if not os.environ.get('GORUN') else [T + '/proto/gorun/gorun'])
    ran = subprocess.run(runner + [tune, str(head['L']), str(mapped), str(defers),
                                   str(head['frames'])],
                         capture_output=True, text=True, env=dict(os.environ, TICKED_TRACE='1'))
    bad = [0, 0, 0]
    mywrong = None
    shown = 0
    for line in ran.stderr.splitlines():
        w = line.split()
        if w and w[0] == 'T':
            f = int(w[1])
            for e in range(4):
                sel, mark, first = map(int, w[2 + e].split(':'))
                x = lines.get((f, e))
                if x is None:
                    continue
                fs = '-' if first == -1 else ('w' if first == -2 else str(first))
                what = []
                if sel != x['sel']:
                    bad[0] += 1; what.append('sel %d/%d' % (sel, x['sel']))
                if mark != x['mark']:
                    bad[1] += 1; what.append('mark %02X/%02X' % (mark, x['mark']))
                if fs != x['first']:
                    bad[2] += 1; what.append('first %s/%s' % (fs, x['first']))
                if what and shown < 3:
                    shown += 1
                    print('   frame %d effect %d: %s' % (f, e, ', '.join(what)))
        elif w and w[0] == 'wrong':
            mywrong = [tuple(map(int, x.split(':'))) for x in w[1:]]
        elif line.strip():
            print('   ' + line)
    same = 'same' if mywrong == wrong else 'DIFFER %s/%d' % (None if mywrong is None else len(mywrong), len(wrong))
    print('%-46s %6d: sel %d mark %d first %d; wrong %s' % (name[:46], len(lines), bad[0], bad[1], bad[2], same))
