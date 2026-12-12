"""The ring each tool writes against the rig's rule: for each tune of the
kit, ymxr-sndh -buffered (with and without -abs) and ymxr-prg with -fill,
-fill1f and -fill9f, the stub's ring is N + 1 times the rig's S of the
tune on the file's core at the G the program writes (ym/slots/kit.txt,
the rig's slot_bytes)."""
import glob, os, struct, subprocess, sys
T = '/Users/rapido/git/YMXR-473-work/tools'
BIN = sys.argv[1] if len(sys.argv) > 1 else T + '/tmp/gobin'
rig = {}
for line in open(T + '/tree/ym/slots/kit.txt'):
    f = line.split()
    rig[(f[0], f[1])] = {0: int(f[2]), 102: int(f[3]), 506: int(f[4])}
def run(tool, data, *args):
    r = subprocess.run([BIN + '/' + tool, '-silent', *args], input=data, capture_output=True)
    assert r.returncode == 0, (tool, args, r.stderr.decode())
    return r.stdout
def family(flags):
    d, m, p = flags & 8, flags & 16, flags & 4
    if not m:
        return 'defer' if d else 'plain'
    return ('' if p else 'abs-') + ('defer-' if d else '') + 'map'
n = 0
for path in sorted(glob.glob(T + '/tree/doc/conformance/tunes/*.ymxr')):
    name = os.path.basename(path)
    if name == 'wrong-version.ymxr':
        continue
    # at 50 Hz, a rate the program's VBL plays at; S is the same at any
    tune = bytearray(open(path, 'rb').read())
    tune[6:8] = struct.pack('>H', 50)
    tune = bytes(tune)
    for sw in ([], ['-abs']):
        sndh = run('ymxr-sndh', tune, '-buffered', *sw)
        core = sndh.find(b'YMXS') - 12
        flags = struct.unpack('>H', sndh[core + 22:core + 24])[0]
        fam = family(flags)
        for fill, ahead in ((None, 4), ('-fill1f', 1), ('-fill9f', 9)):
            prg = run('ymxr-prg', sndh, *([fill] if fill else []))
            ring = struct.unpack('>I', prg[28 + 30:28 + 34])[0]
            g = struct.unpack('>H', prg[-6:-4])[0]
            want = (ahead + 1) * rig[(name, fam)][g]
            print('%-24s %-14s %-8s G %3d ring %5d rig %5d %s' % (name, fam, fill or '-',
                  g, ring, want, 'ok' if ring == want else 'DIFF'))
            n += ring != want
print('differences', n)
