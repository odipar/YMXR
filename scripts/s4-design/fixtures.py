"""Build the rig's deferred-start cases (test_ymxr.deferred) into fix/."""
import sys, os, shutil
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s4-design/tools')
from common import *
out = '/private/tmp/claude-504/s/030295990810/scratchpad/s4-design/fix'
real_built = t.built
def built(name, tune, checked=False):
    at, v = real_built(name, tune, checked)
    dst = os.path.join(out, os.path.basename(at))
    shutil.move(at, dst)
    shutil.rmtree(os.path.dirname(at), ignore_errors=True)
    print(dst, v, flush=True)
    return dst, v
t.built = built
t.check = lambda *a, **k: (1, [1])
t.played_on = lambda at, code, symbols: (code, symbols)
t.pending_stops = lambda *a, **k: 1
t.deferred(None, None)
