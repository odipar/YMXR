"""Assemble the worktree's YMXR.S with defines and print symbols: sym.py
'defines' name..., or with no names the size. Each name's offset in hex
and decimal."""
import os, subprocess, sys
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s2dimpl'
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
defs = sys.argv[1].split()
out, lst = D + '/asm/s.bin', D + '/asm/s.lst'
r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + TREE + '/68k'] + defs +
                   ['-o', out, TREE + '/68k/YMXR.S'], capture_output=True)
if r.returncode:
    print(r.stdout.decode()[-3000:], r.stderr.decode()[-3000:])
    sys.exit(1)
sym = {}
for line in open(lst):
    p = line.split()
    for i in range(0, len(p) - 2, 3):
        if p[i + 2] in ('t', 'a') and len(p[i + 1]) == 16:
            try:
                sym.setdefault(p[i], int(p[i + 1], 16))
            except ValueError:
                pass
print('size', os.path.getsize(out))
for n in sys.argv[2:]:
    v = sym.get(n)
    print(n, 'missing' if v is None else '%X %d' % (v, v))
