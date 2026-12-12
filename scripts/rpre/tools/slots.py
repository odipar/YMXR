"""The rig's run with a line of each tune's slot: test_ymxr.py's main()
with the arguments, and for each tune buffered_pair plays, a line
"slot NAME S FRAME_MAX G SG": S the slot of the run's ring, FRAME_MAX the
core's, G the subtune's G as the tools write it into a program (0 without
an effect, 506 with one and a sync of a voice, 102 otherwise) and SG the
slot at that G. Run from 68k/test/emu of the tree."""
import os
import sys

sys.argv = ["test_ymxr.py"] + sys.argv[1:]
sys.path.insert(0, os.getcwd())
import test_ymxr as t

played = t.buffered_pair


def pair(path, work, plain, buffered, frames):
    out = played(path, work, plain, buffered, frames)
    if not isinstance(out, str):
        tune, _, other = out
        g = 0 if not tune.effects & 15 else (506 if tune.syncs else 102)
        code = (other.code, other.symbols)
        print("slot %s %d %d %d %d" % (os.path.basename(path), other.slot,
                                       other.symbols["FRAME_MAX"], g,
                                       t.slot_bytes(tune, code, g)))
    return out


t.buffered_pair = pair
t.main()
