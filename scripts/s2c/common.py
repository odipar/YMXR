import sys, os
D = '/private/tmp/claude-504/s/030295990810/scratchpad/s2c'
os.environ['TMPDIR'] = D + '/tmp'
os.environ['PATH'] = D + '/guard:' + os.environ['PATH']
os.environ['YMXR_JVM_FLAGS'] = '-XX:TieredStopAtLevel=1 -Djava.io.tmpdir=' + D + '/tmp'
import tempfile
tempfile.tempdir = D + '/tmp'
TREE = D + '/tree'
argv = sys.argv
sys.argv = ['x'] + (['-map'] if os.environ.get('MAP') == '1' else []) + (['-abs'] if os.environ.get('ABS') == '1' else [])
sys.path.insert(0, TREE + '/68k/test/emu')
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
import test_ymxr as t
t.DTX_WRITE = os.environ['DTX_WRITE']
sys.argv = argv
WORK = D + '/work' + os.environ.get('W', '')
os.makedirs(WORK, exist_ok=True)

def info(path):
    file, _ = t.convert(path, WORK)
    bound = t.bind(file, WORK)
    if bound is None:
        return None
    return file, bound, t.Tune(bound, WORK)
