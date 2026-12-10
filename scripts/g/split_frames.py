"""The rig's -split on the copy, with each frame's cycles kept: the plain
call, the advance and the buffered play call, a list each, written as JSON
to argv[1]; the rest of argv is the rig's."""
import importlib.util, json, sys
out = sys.argv[1]
rig = "/private/tmp/claude-504/s/030295990810/scratchpad/g/tree/68k/test/emu/test_ymxr.py"
sys.argv = [rig] + sys.argv[2:]
spec = importlib.util.spec_from_file_location("test_ymxr", rig)
m = importlib.util.module_from_spec(spec)
sys.modules["test_ymxr"] = m
spec.loader.exec_module(m)
kept = {}
orig = m.split_tune


def split_tune(path, *a):
    r = orig(path, *a)
    if not isinstance(r, str):
        kept[path] = dict(plain=r[0], advance=r[1], play=r[2])
        json.dump(kept, open(out, "w"))
    return r


m.split_tune = split_tune
import tempfile
tempfile.tempdir = tempfile.mkdtemp(prefix="ymxr-run-")
m.main()
