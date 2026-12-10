import sys, struct
sys.argv = ['x']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import os
os.environ.setdefault('DTX_WRITE', '/Users/rapido/git/DTX/bin/dtx-write')
import test_ymxr as t
t.DTX_WRITE = '/Users/rapido/git/DTX/bin/dtx-write'

def rows_of(file):
    _, count, table_at, _, index_at = t.tune_file(file)
    entries = [t.long_at(file, index_at + 4 * n) for n in range(count)]
    starts = [e & ~t.COUNTED for e in entries if e]
    table = file[table_at:starts[0] if starts else len(file)]
    r = t.spawned([t.DTX_WRITE, '-text'], input=table, capture_output=True)
    assert r.returncode == 0, r.stderr.decode()
    lines = r.stdout.decode().splitlines()
    return [list(map(int, l.split(','))) for l in lines if l and l[0].isdigit()]

def nodefer(src, dst):
    file = open(src, 'rb').read()
    rows = rows_of(file)
    edits = {}
    for r, row in enumerate(rows):
        for c in (16, 20, 24, 28):
            v = row[c]
            if v & 0x80 and v & 0x08:
                edits[(r, c)] = v & ~0x08
                print('row', r, 'col', c, hex(v), '->', hex(v & ~8))
    out = bytearray(t.edited(file, edits))
    out[8] &= ~0x10
    open(dst, 'wb').write(bytes(out))

if __name__ == '__main__':
    nodefer(sys.argv_real[0], sys.argv_real[1]) if False else None
