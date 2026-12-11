"""Assemble YMXR.S of a tree with defines; print chosen symbols' offsets.
syms.py tree68 label,label,... define..."""
import os, subprocess, sys
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s4'
def syms(tree68, defs, tag):
    out, lst = D + '/asm/%s.bin' % tag, D + '/asm/%s.lst' % tag
    r = subprocess.run(['rmac', '-m68000', '-fr', '-l*' + lst, '-i' + tree68] + defs +
                       ['-o', out, tree68 + '/YMXR.S'], capture_output=True)
    if r.returncode:
        return None, r.stdout.decode() + r.stderr.decode()
    s = {}
    for line in open(lst, errors='replace'):
        p = line.split()
        for i in range(0, len(p) - 2, 3):
            if p[i + 2] in ('t', 'a', 'e') and len(p[i + 1]) == 16:
                try:
                    s.setdefault(p[i], int(p[i + 1], 16))
                except ValueError:
                    pass
    s['_size'] = os.path.getsize(out)
    return s, ''
if __name__ == '__main__':
    tree68, labels = sys.argv[1], sys.argv[2].split(',')
    defs = sys.argv[3:]
    s, err = syms(tree68, defs, 'x')
    if s is None:
        print('FAIL', err[:3000]); sys.exit(1)
    print(' '.join('%s=%s' % (l, s.get(l)) for l in labels + ['_size']))
