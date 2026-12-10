"""Rows a change of the rig's timer conventions can move: a select without
a reset, by effect, with whether it changes the select and whether the
count column is set. usage scan.py tune..."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
for p in sys.argv[1:]:
    try:
        r = info(p)
    except Exception as e:
        print('%-44s %s' % (os.path.basename(p)[:44], str(e)[:60])); continue
    if r is None:
        continue
    file, bound, tune = r
    sel = [0, 0, 0, 0]
    change = []
    nocount = []
    for k, row in enumerate(tune.rows):
        for i in range(4):
            c = 14 + 4 * i
            ctl, cnt = row[c + 2], row[c + 3]
            if ctl & 0x80:
                s = ctl & 7
                if not ctl & 0x40:
                    if sel[i] and s and s != sel[i]:
                        change.append((k, i))
                    if not cnt and not ctl & 0x10:
                        nocount.append((k, i))
                sel[i] = s
    if change or nocount:
        print('%-44s select changes %d %s; selects without a count %d %s' % (
            os.path.basename(p)[:44], len(change), change[:4], len(nocount), nocount[:4]))
