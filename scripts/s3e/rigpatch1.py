import os
p = os.path.expanduser('~/git/YMXR-473/68k/test/emu/test_ymxr.py')
s = open(p).read()


def rep(old, new, count=1):
    global s
    n = s.count(old)
    assert n == count, (old[:80], n)
    s = s.replace(old, new)


rep("""        global MOST_FRAMES
        MOST_FRAMES = int(said)
""", """        global MOST_FRAMES
        MOST_FRAMES = int(said)
    length = next((a for a in sys.argv[1:] if a.startswith("-length")), None)
    if length is not None:
        said = length[len("-length"):]
        try:
            cycles = float(said)
        except ValueError:
            cycles = 0
        if not 1 <= cycles < 65536 * 64:
            raise SystemExit("-length reads a frame's length in MFP cycles and not " + said)
        global LENGTH
        LENGTH = cycles
""")
rep("# every tune whole, as a full run does.\nMOST_FRAMES = None\n",
    """# every tune whole, as a full run does.
MOST_FRAMES = None
# -length: the host's frame length in MFP cycles that the rig writes in the
# ring's header and places the play calls of -ticked apart, or None for L0,
# 2,457,600 over the tune's rate (#473, decision 11).
LENGTH = None
""")
rep("from unicorn import (Uc, UcError, UC_ARCH_M68K, UC_MODE_BIG_ENDIAN,\n"
    "                     UC_HOOK_MEM_WRITE, UC_HOOK_MEM_READ, UC_HOOK_CODE)",
    "from unicorn import (Uc, UcError, UC_ARCH_M68K, UC_MODE_BIG_ENDIAN,\n"
    "                     UC_HOOK_MEM_WRITE, UC_HOOK_MEM_READ, UC_HOOK_CODE, UC_MEM_WRITE)")

rep('''def buffered_pair(path, work, plain, buffered, frames):''',
    open(os.path.join(os.path.dirname(__file__), 'rigpatch1.txt')).read()
    + '''def buffered_pair(path, work, plain, buffered, frames, loaded=None, length=0):''')

rep('''    bound = bind(file, work)
    if bound is None:
        return "the binder rejects it"
    tune = Tune(bound, work)
    later = [BUFFERED_LATER[b - 4] for b in range(4, 8)
             if tune.effects >> b & 1 and not (b == 5 and MAP)]
    if later:
        return ", ".join(later)''', '''    bound = bind(file, work)
    if bound is None:
        return "the binder rejects it"
    tune = Tune(bound, work)
    later = [BUFFERED_LATER[b - 4] for b in range(4, 8)
             if tune.effects >> b & 1 and not (b == 5 and MAP)]
    if later:
        return ", ".join(later)
    if loaded is None:
        loaded = scheduled(path, work, plain, buffered, file, bound) or bound''')
rep('''        other = Machine(buffered[0], buffered[1], bound)
    finally:
        AREA_AFTER = False
    head = 0
    if frames:
        head = BUFFERED_HEAD
        other.mu.mem_write(head, struct.pack(
            ">IIHHI", BUFFERED_RING, (frames + 1) * buffered[1]["FRAME_MAX"], 0, 0, 0))''',
    '''        other = Machine(buffered[0], buffered[1], loaded)
    finally:
        AREA_AFTER = False
    head = 0
    if frames:
        head = BUFFERED_HEAD
        other.mu.mem_write(head, ring_header((frames + 1) * buffered[1]["FRAME_MAX"],
                                             host_length(tune.rate) if length == 0
                                             else MFP_CLOCK * 65536 // tune.rate))''')
rep("""            clocks = MFP_CLOCK / tune.rate
            while watch.advance(name):
                pass
            wrote = None
            for frame in range(most):""", """            clocks = host_length(tune.rate) / 65536.0
            while watch.advance(name):
                pass
            wrote = None
            for frame in range(most):""")
open(p, 'w').write(s)
print("patched")
