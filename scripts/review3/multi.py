"""Subtunes of one loaded player, each core inited with one bound tune after
another in one memory, as a set inits one loaded copy for each subtune:
the plain core and the buffered core side by side, -ticked's comparison
of every play call and tick in each subtune, the stop's writes between.
usage: multi.py [-map] [-abs] [-nostop] tune:frames tune:frames ...
A tune is a path; the same path twice is one subtune inited again."""
import os, sys, struct
D = '/private/tmp/claude-504/s/030295990810/scratchpad/review3'
flags = [a for a in sys.argv[1:] if a.startswith('-')]
steps = [a for a in sys.argv[1:] if not a.startswith('-')]
sys.argv = ['test_ymxr.py'] + [f for f in flags if f in ('-map', '-abs')]
sys.path.insert(0, D + '/tree/68k/test/emu')
import test_ymxr as t
t.PCREL = '-abs' not in flags
t.DEFINES[:] = (['-dYMXR_PCREL=0'] if not t.PCREL else []) + ([t.MAP_ON] if '-map' in flags else [])
t.DTX_WRITE = os.environ['DTX_WRITE']
NOSTOP = '-nostop' in flags
work = D + '/work'

plain, buffered = t.buffered_builds()
order, bounds, tunes = [], {}, {}
for step in steps:
    path, frames = step.rsplit(':', 1)
    if path not in bounds:
        file, _ = t.convert(path, work)
        bounds[path] = t.bind(file, work)
        tunes[path] = t.Tune(bounds[path], work)
    order.append((path, int(frames)))
paths = list(bounds)
blob, at = b'', {}
for p in paths:
    blob += b'\0' * ((-len(blob)) % 256)
    at[p] = len(blob)
    blob += bounds[p]
one = t.Machine(plain[0], plain[1], blob)
FILE1 = t.FILE
other = t.Machine(buffered[0], buffered[1], blob)
FILE2 = t.FILE
for p in paths[1:]:
    one.image(FILE1 + at[p], bounds[p])
    other.image(FILE2 + at[p], bounds[p])
watch = t.Advances(other, buffered[1])
WS, HEAD = t.BUFFERED_WS, t.BUFFERED_HEAD
fails = 0
for n, (path, frames) in enumerate(order):
    tune, name = tunes[path], '%d:%s' % (n + 1, os.path.basename(path)[:32])
    if n and not NOSTOP:
        a, b = one.call('stop', a0=WS), other.call('stop', a0=WS)
        if (one.psg, one.mfp) != (other.psg, other.mfp):
            print('%s: the stop writes %r against %r' % (name, (one.psg, one.mfp),
                                                         (other.psg, other.mfp)))
    other.mu.mem_write(HEAD, struct.pack('>IIHHI', t.BUFFERED_RING,
                                         (t.BUFFERED_AHEAD + 1) * buffered[1]['FRAME_MAX'],
                                         0, 0, 0))
    r1 = one.call('init', a0=FILE1 + at[path], a1=WS)
    r2 = other.call('init', a0=FILE2 + at[path], a1=WS, a3=HEAD)
    if (r1, r2) != (0, 0) or (one.mfp != other.mfp):
        print('%s: init %d %d, MFP %r against %r' % (name, r1, r2, one.mfp, other.mfp))
    model = t.TickModel(other, buffered[1], tune)
    timers = t.Timers.of_machine(one, tune.effects, t.claims_of(
        one, WS, plain[1], tune.claim_list is not None))
    one.timers = other.timers = model.timers = timers
    timers.apply(one.mfp)
    clocks = t.MFP_CLOCK / tune.rate
    while watch.advance(name):
        pass
    wrote, ticks = None, 0
    try:
        for frame in range(frames):
            watch.advance(name)
            wrote = model.before(frame, timers)
            if wrote:
                break
            model.rows(frame, [])
            first = one.call('play', a0=WS)
            then = other.call('play', a0=WS)
            if (first, one.psg, one.mfp) != (then, other.psg, other.mfp):
                wrote = 'frame %d: %r against %r' % (frame, (first, one.psg[:6], one.mfp[:6]),
                                                     (then, other.psg[:6], other.mfp[:6]))
                break
            if first == 0xFFFFFFFF:
                break
            timers.apply(one.mfp)
            wrote = model.follow([timers.period(e) for e in range(4)])
            if wrote:
                break
            fired = [0, 0, 0, 0]
            for i in timers.due(clocks):
                one.interrupt(t.TIMER[i]['vector'])
                other.interrupt(t.TIMER[i]['vector'])
                ticks += 1
                fired[i] += 1
                if (one.psg, one.mfp) != (other.psg, other.mfp):
                    wrote = 'frame %d, a tick of effect %d: %r against %r' % (
                        frame, i, (one.psg, one.mfp), (other.psg, other.mfp))
                    break
                timers.apply(one.mfp)
            wrote = wrote or model.check(frame, fired)
            if wrote:
                break
    except AssertionError as bad:
        wrote = 'stopped: %s' % str(bad)[:200]
    ws = lambda f: other.byte(WS + t.equate(f, buffered[1]))
    trk = ''.join('T' if model.track[e] else '-' for e in range(4))
    print('%-36s rate %3d tracked %s skip %d L %d: %s' % (
        name, tune.rate, trk, ws('WS_SKIP'), other.long(WS + t.equate('WS_L', buffered[1])),
        wrote or '%d frames and %d ticks as the plain player' % (frames, ticks)))
    fails += bool(wrote)
    if wrote:
        break
sys.exit(1 if fails else 0)
