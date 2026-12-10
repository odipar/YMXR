"""V1 to V3 of pass 3b: the fixture of sources that play once on seven
lookup kinds, one effect, with a row edited, under tunes/."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
base = '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tunes/' \
    'map-sources-that-play-once-on-seven-lookup-kinds-one-effect.ymxr'
file = open(base, 'rb').read()
for name, edits in (('v1-remap-after-the-halt', {(2, 30): 0x82}),
                    ('v2-select-alone-on-the-halted-timer', {(2, 16): 0x84}),
                    ('v3-count-change-while-the-source-plays', {(1, 17): 50})):
    out = D + '/tunes/map-' + name + '.ymxr'
    open(out, 'wb').write(t.edited(file, edits))
    print(out)
