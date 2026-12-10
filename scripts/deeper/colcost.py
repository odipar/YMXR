"""The schedule column's cost per frame under DTX3, DTX4 and DTX5: the
advance's cycles of the buffered core (-split's advance) with the tune's
table packed at each variant, without and with the column, the column
the exact model's halts of every effect (a column the core leaves unread:
a non-map tune, bit 4 clear). usage: colcost.py frames tune (ABS=1)."""
import sys, struct, re
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/deeper/tools')
from common import *
frames = int(sys.argv[1])
t.MOST_FRAMES = frames
t.PCREL = os.environ.get('ABS') != '1'
sys.path.insert(0, os.path.join(t.DTX_REPO, '68k', 'test', 'emu'))
import test_dtx
t.with_movep(test_dtx)
defs = ['-dYMXR_PCREL=0'] if not t.PCREL else []
plain, buffered = t.build(defs), t.build(defs + [t.BUF_ON])
path = sys.argv[2]
file, _ = t.convert(path, WORK)
bound = t.bind(file, WORK)
run = t.schedule_run(path, WORK, plain, buffered, bound, frames)
column, _, _ = t.schedule_of(run, 15)
_, count, table_at, _, index_at = t.tune_file(file)
entries = [t.long_at(file, index_at + 4 * n) for n in range(count)]
starts = [e & ~t.COUNTED for e in entries if e]
table = file[table_at:starts[0] if starts else len(file)]
text = t.spawned([t.DTX_WRITE, '-text'], input=table, capture_output=True).stdout.decode()
k, C = table[18], struct.unpack('>H', table[8:10])[0]


def lines(extra):
    out, row = [], 0
    for line in text.splitlines():
        if extra and line.startswith('#'):
            line = re.sub(r'(\d+) columns', lambda m: '%d columns' % (int(m.group(1)) + 1), line)
        elif extra and line.startswith('c0,'):
            line += ',c%d' % C
        elif extra and line and line[0].isdigit():
            line += ',%d' % column[row]
            row += 1
        out.append(line)
    return ('\n'.join(out) + '\n').encode()


def spliced(image):
    out = bytearray(bound[:t.long_at(bound, 16)]) + image
    struct.pack_into('>I', out, 12, t.long_at(image, 20))
    struct.pack_into('>I', out, 20, t.long_at(image, 24))
    return bytes(out)


def advance_cycles(loaded):
    pair = t.buffered_pair(path, WORK, plain, buffered, 1, loaded=loaded)
    _, one, other = pair
    c = t.CyclesOn(test_dtx)
    c.attach(other)
    cycles = []
    for f in range(frames):
        c._settle(None)
        b = c.cycles
        other.call('advance', a0=t.BUFFERED_WS)
        c._settle(None)
        cycles.append(c.cycles - b)
        if one.call('play', a0=t.BUFFERED_WS) == 0xFFFFFFFF:
            break
        other.call('play', a0=t.BUFFERED_WS)
    return cycles


print('%s: %d halts in the column over %d frames' % (os.path.basename(path),
                                                       sum(bin(b).count('1') for b in column), frames))
for v in (3, 4, 5):
    got = []
    for extra in (False, True):
        P = -(-(C + extra) // k) * k
        ring = P * max(2, 960 // P if v < 5 else 2)
        args = [t.DTX_WRITE, '-v%d' % v, '-k%d' % k, '-m%d' % ring]
        r = t.spawned(args, input=lines(extra), capture_output=True)
        assert r.returncode == 0, r.stderr.decode()
        r = t.spawned([os.path.join(t.ROOT, 'bin', 'run'), 'org.dtx.Packager'], input=r.stdout,
                      capture_output=True)
        assert r.returncode == 0, r.stderr.decode()
        cycles = advance_cycles(spliced(r.stdout))
        got.append((sum(cycles) / float(len(cycles)), max(cycles), len(r.stdout)))
    print('DTX%d: the advance avg %.0f most %d, image %d bytes; with the column avg %.0f most %d,'
          ' image %d bytes: %+.0f a frame on average, %+d at the most' % (
              v, got[0][0], got[0][1], got[0][2], got[1][0], got[1][1], got[1][2],
              got[1][0] - got[0][0], got[1][1] - got[0][1]))
