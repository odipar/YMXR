"""The rig's Tune of a tune file, through the rig of tools/rig."""
import os, sys, tempfile
T = '/Users/rapido/git/YMXR-473-work/tools'
os.makedirs(T + '/tmp', exist_ok=True)
os.environ['TMPDIR'] = T + '/tmp'
os.environ['YMXR_JVM_FLAGS'] = '-Djava.io.tmpdir=' + T + '/tmp'
os.environ.setdefault('YMXR_CACHE', T + '/tmp/cache')
tempfile.tempdir = T + '/tmp'
os.environ['DTX_REPO'] = os.path.expanduser('~/git/DTX')
os.environ['DTX_WRITE'] = os.path.expanduser('~/git/DTX/bin/dtx-write')
argv = sys.argv
sys.argv = ['x', '-map']
sys.path.insert(0, T + '/rig/68k/test/emu')
import test_ymxr as t
sys.argv = argv

def tune_of(path):
    work = tempfile.mkdtemp()
    file = open(path, 'rb').read()
    bound = t.bind(file, work)
    return t.Tune(bound, work)
