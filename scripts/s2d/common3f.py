import sys, os
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s2d'
os.environ['TMPDIR'] = D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
TREE = D + '/tree3f'
argv = sys.argv
sys.argv = ['x', '-map']
sys.path.insert(0, TREE + '/68k/test/emu')
os.environ['DTX_REPO'] = '/Users/rapido/git/DTX'
os.environ['DTX_WRITE'] = '/Users/rapido/git/DTX/bin/dtx-write'
import test_ymxr as t
t.DTX_WRITE = '/Users/rapido/git/DTX/bin/dtx-write'
sys.argv = argv
WORK = D + '/work'
os.makedirs(WORK, exist_ok=True)
KIT = TREE + '/doc/conformance/tunes'

def info(path):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return None
    return file, bound, t.Tune(bound, WORK)
