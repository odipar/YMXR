"""Which play-side sync routines and advance paths a buffered run reaches:
cover.py [-abs] tune..."""
import sys, os, tempfile
sys.path.insert(0, os.path.expanduser("~/git/YMXR-473/68k/test/emu"))
import test_ymxr as T
from unicorn import UC_HOOK_CODE
T.PCREL = "-abs" not in sys.argv
if not T.PCREL:
    T.DEFINES = T.DEFINES + ["-dYMXR_PCREL=0"]
plain, buffered = T.buffered_builds()
work = tempfile.mkdtemp(prefix="cover")
names = ["ymxr_pss", "ymxr_pws", "ymxr_pws0", "ymxr_psync", "ymxr_pfirst",
         "ymxr_syncreset", "ymxr_ssel", "ymxr_syncenv", "ymxr_sregs", "ymxr_widereset"]
for path in [a for a in sys.argv[1:] if not a.startswith("-")]:
    pair = T.buffered_pair(path, work, plain, buffered, T.BUFFERED_AHEAD)
    if isinstance(pair, str):
        print(path, pair); continue
    tune, one, other = pair
    sy = buffered[1]
    counts = {n: 0 for n in names}
    for n in names:
        at = T.CODE + sy[n]
        def hit(mu, address, size, data, n=n):
            counts[n] += 1
        other.mu.hook_add(UC_HOOK_CODE, hit, begin=at, end=at)
    timers = T.Timers.of_machine(one, tune.effects, T.claims_of(one, T.BUFFERED_WS, plain[1], tune.claim_list is not None))
    timers.apply(one.mfp)
    clocks = T.MFP_CLOCK / tune.rate
    while other.call("advance", a0=T.BUFFERED_WS):
        pass
    for frame in range(T.BUFFERED_FRAMES):
        other.call("advance", a0=T.BUFFERED_WS)
        first = one.call("play", a0=T.BUFFERED_WS)
        then = other.call("play", a0=T.BUFFERED_WS)
        if (one.psg, one.mfp) != (other.psg, other.mfp):
            print("frame", frame, "differs"); break
        if first == 0xFFFFFFFF:
            break
        timers.apply(one.mfp)
        for i in timers.due(clocks):
            one.interrupt(T.TIMER[i]["vector"]); other.interrupt(T.TIMER[i]["vector"])
            timers.apply(one.mfp)
    print(os.path.basename(path), frame, counts)
