"""The rig's main in the copy with its cap of frames raised to -frames:
usage rigwhole.py flags... tune."""
import os
import sys
E = '/private/tmp/claude-504/s/030295990810/scratchpad/hosttimer/b473/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
most = next(int(a[len('-frames'):]) for a in sys.argv if a.startswith('-frames'))
import test_ymxr as t
t.BUFFERED_FRAMES = max(t.BUFFERED_FRAMES, most)
t.main()
