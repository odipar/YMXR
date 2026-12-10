"""The instructions of the slot code played at a frame: slot473.py TREE tune frame [flags]"""
import os, sys, tempfile, shutil, atexit, struct
tempfile.tempdir = tempfile.mkdtemp(dir="/private/tmp/claude-504/s/030295990810/scratchpad")
atexit.register(shutil.rmtree, tempfile.tempdir, True)
tree = os.path.expanduser(sys.argv[1]); name = sys.argv[2]; at = int(sys.argv[3]); flags = sys.argv[4:]
os.environ.setdefault("DTX_WRITE", os.path.expanduser("~/git/DTX/bin/dtx-write"))
sys.argv = ["x"]
sys.path.insert(0, os.path.join(tree, "68k", "test", "emu"))
import test_ymxr as t
from unicorn import UC_HOOK_CODE
plain, buffered = t.build(flags), t.build([t.BUF_ON] + flags)
work = tempfile.mkdtemp()
_, one, other = t.buffered_pair(name, work, plain, buffered, 1)
sy = {a + t.CODE: n for n, a in buffered[1].items() if not n.startswith(".")}
names = sorted(sy)
import bisect
log = []
def code(mu, address, size, data):
    if on[0]:
        w = struct.unpack(">H", mu.mem_read(address, 2))[0]
        if 0x70100 <= address < 0x78000:
            log.append("  slot %05x  %04x" % (address, w))
        else:
            i = bisect.bisect(names, address) - 1
            log.append("        %s+%d  %04x" % (sy[names[i]], address - names[i], w))
on = [False]
other.mu.hook_add(UC_HOOK_CODE, code)
for frame in range(at + 1):
    other.call("advance", a0=t.BUFFERED_WS)
    one.call("play", a0=t.BUFFERED_WS)
    on[0] = frame == at
    other.call("play", a0=t.BUFFERED_WS)
    on[0] = False
print("\n".join(log))
