"""The tail check of each map core of the worktree: for plain and buffered,
the bytes ymxr_ref to ymxr_handlers, the tail (ymxr_handlers to the end) and
the first instance pad. tail.py [extra defines]"""
import os, subprocess, sys
D = '/private/tmp/claude-504/s/030295990810/scratchpad/ccost'
TREE = os.environ.get('TREE', D + '/tree')
def syms(defs):
    out, lst = D + '/asm/tail%d' % os.getpid() + '.bin', D + '/asm/tail%d' % os.getpid() + '.lst'
    r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + defs +
                       ['-o', out, TREE + '/68k/YMXR.S'], capture_output=True)
    if r.returncode:
        return None
    s = {}
    for line in open(lst):
        p = line.split()
        for i in range(0, len(p) - 2, 3):
            if p[i + 2] in ('t', 'a') and len(p[i + 1]) == 16:
                try:
                    s.setdefault(p[i], int(p[i + 1], 16))
                except ValueError:
                    pass
    s['_size'] = os.path.getsize(out)
    return s
bad = 0
for perf in (0, 1):
    for abs_ in (0, 1):
        for cb in (0, 1):
            d = ['-dYMXR_MAP=1'] + (['-dYMXR_PERF=1'] if perf else []) + \
                (['-dYMXR_PCREL=0'] if abs_ else []) + (['-dYMXR_CALLBACKS=1'] if cb else [])
            p, b = syms(d), syms(d + ['-dYMXR_BUFFERED=1'])
            if b is None:
                print(d, 'buffered fails'); bad += 1; continue
            row = []
            for s in (p, b):
                pad = (s['ymxr_ref'] - (s['ymxr_look'] + s['KEY_LT'])) & 255
                row.append((s['ymxr_handlers'] - s['ymxr_ref'], s['_size'] - s['ymxr_handlers'], pad))
            ok = row[1][1] <= row[0][1]
            bad += not ok
            print('perf%d abs%d cb%d plain region %d tail %d pad %d; buffered region %d tail %d pad %d; delta %d %s' % (
                perf, abs_, cb, row[0][0], row[0][1], row[0][2], row[1][0], row[1][1], row[1][2],
                row[1][0] - row[0][0], 'ok' if ok else 'TAIL OVER'))
print('bad', bad)
