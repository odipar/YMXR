"""V4 to V7 of pass 3d: the fixture of sources that play once on seven
lookup kinds, one effect, with a stop in row 1 and the rows after it
edited, under s3d/tunes/: the rows that read a stopped timer's place or
its periods left (ymxr_mres)."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3d/tools')
from common import *
base = '/private/tmp/claude-504/s/030295990810/scratchpad/s3-design/tunes/' \
    'map-sources-that-play-once-on-seven-lookup-kinds-one-effect.ymxr'
file = open(base, 'rb').read()
for name, edits in (('v4-stop-then-a-select-alone', {(1, 15): 0x80, (2, 16): 0x84}),
                    ('v5-stop-then-a-start-at-the-kept-place', {(1, 15): 0x80, (2, 15): 0x81,
                                                                (2, 16): 0x84}),
                    ('v6-stop-and-count-then-a-select', {(1, 15): 0x80, (1, 17): 50,
                                                         (2, 16): 0x84}),
                    ('v7-stop-then-a-place-reset-and-select', {(1, 15): 0x80, (2, 16): 0xA4}),
                    ('v8-reset-on-the-running-timer-then-a-kept-start', {(1, 16): 0xC0,
                                                                         (2, 15): 0x81,
                                                                         (2, 16): 0x84})):
    out = D + '/tunes/map-' + name + '.ymxr'
    open(out, 'wb').write(t.edited(file, edits))
    print(out)
