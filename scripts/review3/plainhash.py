"""The hash of the plain and the buffered core of each switch set."""
import sys, hashlib
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
sys.argv = ['test_ymxr.py']
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
for defs in ([], ['-dYMXR_PCREL=0'], [t.MAP_ON], [t.MAP_ON, '-dYMXR_PCREL=0']):
    p = t.build(defs)[0]; b = t.build(defs + [t.BUF_ON])[0]
    print(' '.join(defs) or 'pcrel', 'plain', hashlib.sha1(p).hexdigest()[:12], len(p), 'buffered', len(b))
