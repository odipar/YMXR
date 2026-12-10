"""The tunes stage 2d adds, as paths: square-sync, the kit's tunes that copy
from frame, the no-defer twins of the three that defer, and copy_cases."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common import *
def tunes():
    out = [TREE + '/ym/square-sync/square-sync.ymxr']
    for n in ('copy-from-frame', 'sync-heads', 'sync-targets'):
        out.append(KIT + '/%s.ymxr' % n)
    for n in ('sync', 'sync-copies', 'sync-start-copies'):
        out.append(t.undeferred(KIT + '/%s.ymxr' % n, WORK))
    out += [at for _, at in t.copy_cases()]
    return out
if __name__ == '__main__':
    for p in tunes():
        print(p)
