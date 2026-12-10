"""The mapped fixtures and the no-defer twins of mapped and sync-volume, as files under tunes/."""
import sys, shutil
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tools')
from common import *
out = D + '/tunes'
for title, at, _ in t.mapped_tunes():
    shutil.copy(at, os.path.join(out, 'map-' + os.path.basename(at)))
for one in ('mapped.ymxr', 'sync-volume.ymxr'):
    t.undeferred(os.path.join(KIT, one), out)
print(t.fallback_tune())
shutil.copy(t.fallback_tune(), os.path.join(out, 'fallback.ymxr'))
