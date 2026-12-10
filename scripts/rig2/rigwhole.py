"""The rig's main with its cap of frames raised to -frames: usage rigwhole.py flags... tune."""
import sys, os
E = '/private/tmp/claude-504/s/030295990810/scratchpad/rig2/tree/68k/test/emu'
sys.path.insert(0, E)
os.chdir(E)
most = next((int(a[len('-frames'):]) for a in sys.argv if a.startswith('-frames')), 0)
import test_ymxr as t
t.BUFFERED_FRAMES = max(t.BUFFERED_FRAMES, most)
t.main()
