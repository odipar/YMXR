import sys, os
D = '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2'
os.environ['TMPDIR'] = D + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
TREE = os.environ.get('TREE', '/private/tmp/claude-504/s/030295990810/scratchpad/fpass2/tree')
argv = sys.argv
sys.argv = ['x'] + (['-map'] if os.environ.get('MAP') == '1' else [])
sys.path.insert(0, TREE + '/68k/test/emu')
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
sys.argv = argv
WORK = os.environ.get('WORK', D + '/work')
os.makedirs(WORK, exist_ok=True)
KIT = TREE + '/doc/conformance/tunes'

def kit():
    return sorted(os.path.join(KIT, n) for n in os.listdir(KIT) if n.endswith('.ymxr'))

def info(path):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return None
    return file, bound, t.Tune(bound, WORK)
