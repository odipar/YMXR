"""Stage 1's fit for the buffered cost over the plain call, F + 20 a register
of the block + 8 a byte of the frame's code, per frame of the plain run, with
the code stage 2d appends estimated from fv.py's counts. F = 398. Frame values
emitted: B, those of a register a copy record reads, less those of the slots;
A, every frame value less those of the slots. usage: [ABS=1] est.py tune..."""
import sys, os
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
import fv
from common import *
F = 398
ABS = os.environ.get('ABS') == '1'
START = 50 if ABS else 38           # ymxr_pw0's call and values, three columns at most
SCOPY = 46 if ABS else 40           # ymxr_pwsc's
def frame_bytes(r, every):
    slots = r.get('w4w5', 0) / 2
    b = 0
    if r.get('ymxr_sfirst'):
        b += 8 + 12 * slots          # the call, 0 after the last slot, slots with the copy part
    values = (r['fv'] if every else r['fv-copied']) - r.get('w4w5', 0)
    b += 6 * max(0, values)
    cols = r.get('ymxr_cxon.col', 0)
    b += 6 * max(0, r.get('cx-bytes', 0) - 2 * cols)            # CPUT
    starts = r.get('ymxr_copystart', 0) + r.get('ymxr_copylook', 0)
    aims = max(0, r.get('vector', 0) - starts - r.get('ymxr_scopy', 0) - r.get('csome-restore', 0))
    b += 8 * cols + 8 * min(aims, cols)                         # cxon's aim
    b += 8 * r.get('csome-restore', 0)
    b += START * starts + SCOPY * r.get('ymxr_scopy', 0)
    b += 18 * r.get('ymxr_ssel.copy', 0)
    return b
def report(path, frames):
    rows = fv.run(path, frames)
    out = []
    for every in (False, True):
        over = [F + 20 * r['psg'] + 8 * frame_bytes(r, every) for r in rows]
        plain = [r['cycles'] for r in rows]
        avg_p = sum(plain) / len(plain)
        avg_o = sum(over) / len(over)
        most = max(p + o for p, o in zip(plain, over))
        out.append('%s: over %d against %d on average; most %d against %d' % (
            'A' if every else 'B', avg_o, F + 0.25 * avg_p, most - max(plain), F + 0.4 * max(plain)))
    bmax = max(frame_bytes(r, True) for r in rows)
    print('%s (%d frames) plain %d/%d, bytes at most %d; %s' % (os.path.basename(path)[:44], len(rows),
          avg_p, max(plain), bmax, '; '.join(out)))
    sys.stdout.flush()
if __name__ == '__main__':
    for p in sys.argv[1:]:
        report(p, 1538 if 'square-sync' in p else 300)
