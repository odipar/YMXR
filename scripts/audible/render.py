"""WAV pairs of forced.py's two runs, rendered by RhYMe's chip model
(render/bin/render), and the difference measured. Usage:
render.py forced.pickle out.json. Each run's chip writes become a stream
of timed writes: a call's writes SPACING apart from its start (the play
call at the frame's start, a tick at its time). Per tune: a short pair
around the first difference at or past 1 s, or around the first read
where following differs where no write differs; and for a tune whose
writes differ, a pair of the first 10 s."""
import sys, os, json, pickle, subprocess, wave
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from analyze import episodes

D = '/private/tmp/claude-504/s/030295990810/scratchpad/audible'
MFP = 2457600
SPACING = 32 * MFP / 8021247.0
RATE = 44100
ALIAS = {
    'cuts.ymxr': 'cuts', 'deferred.ymxr': 'deferred', 'sync.ymxr': 'sync',
    'sync-copies.ymxr': 'sync-copies', 'sync-start-copies.ymxr': 'sync-start-copies',
    'a-remap-and-a-retune-with-timerreset-on-a-stopped-timer-kept-by-a-start.ymxr':
        'lookup-remap-stopped-timer',
    'starts-through-a-new-mapping-with-placereset-clear-while-a-source-ticks.ymxr':
        'lookup-new-mapping-placereset-clear',
    'map-v2-select-alone-on-the-halted-timer.ymxr': 'map-v2',
    'map-v4-stop-then-a-select-alone.ymxr': 'map-v4',
    'map-v5-stop-then-a-start-at-the-kept-place.ymxr': 'map-v5',
    'map-v6-stop-and-count-then-a-select.ymxr': 'map-v6',
    'map-v8-reset-on-the-running-timer-then-a-kept-start.ymxr': 'map-v8',
    'crafted-gapped.ymxr': 'crafted-gapped', 'crafted-drifting.ymxr': 'crafted-drifting'}


def stream(run, path):
    out = []
    for frame in run['events']:
        for kind, e, when, psg, mfp in frame:
            k = 0
            for reg, val in psg:
                if reg is not None and reg < 16:
                    out.append((when + k * SPACING, reg, val))
                    k += 1
    out.sort(key=lambda x: x[0])
    with open(path, 'w') as fh:
        for when, reg, val in out:
            fh.write('%.3f %d %d\n' % (when, reg, val))


def render(writes, wav, start, end):
    subprocess.run([D + '/render/bin/render', writes, wav, '%.3f' % start, '%.3f' % end,
                    str(RATE)], check=True)


def samples(wav):
    w = wave.open(wav)
    return np.frombuffer(w.readframes(w.getnframes()), dtype='<i2').astype(np.float64) / 32768


def measure(a, b):
    n = min(len(a), len(b))
    a, b = a[:n], b[:n]
    d = b - a
    block = RATE // 100                       # 10 ms
    k = n // block
    rms = np.sqrt((d[:k * block].reshape(k, block) ** 2).mean(axis=1))
    loud = np.nonzero(rms > 1e-3)[0]          # -60 dBFS
    # the magnitude spectra of 2,048-sample windows: a difference of phase
    # alone leaves them as they are
    win, hop = 2048, 1024
    spec = []
    for s in range(0, n - win, hop):
        h = np.hanning(win)
        sa = np.abs(np.fft.rfft(a[s:s + win] * h))
        sb = np.abs(np.fft.rfft(b[s:s + win] * h))
        spec.append(np.sqrt(((sb - sa) ** 2).sum() / max(1e-12, (sa ** 2).sum())))
    spec = np.array(spec)
    hot = np.nonzero(spec > 0.1)[0]           # -20 dB of the window's spectrum
    return dict(
        peak=float(np.abs(d).max()) if n else 0.0,
        rms=float(np.sqrt((d ** 2).mean())) if n else 0.0,
        rms_plain=float(np.sqrt((a ** 2).mean())) if n else 0.0,
        first_ms=float(loud[0] * 10) if len(loud) else None,
        last_ms=float(loud[-1] * 10 + 10) if len(loud) else None,
        loud_ms=float(len(loud) * 10),
        rms_in=float(np.sqrt((d[loud[0] * block:(loud[-1] + 1) * block] ** 2).mean()))
        if len(loud) else 0.0,
        spec_max=float(spec.max()) if len(spec) else 0.0,
        spec_ms=[float(hot[0] * hop * 1000 / RATE), float((hot[-1] * hop + win) * 1000 / RATE)]
        if len(hot) else None)


def pair(name, a, b, f, start, end, tag):
    stem = '%s/out/%s_f%s' % (D, name, tag)
    for run, which in ((a, 'plain'), (b, 'following')):
        render('%s/out/%s_%s.writes' % (D, name, which), '%s_%s.wav' % (stem, which), start, end)
    m = measure(samples(stem + '_plain.wav'), samples(stem + '_following.wav'))
    m.update(file=os.path.basename(stem), start_s=start / MFP, end_s=end / MFP)
    return m


def main():
    d = pickle.load(open(sys.argv[1], 'rb'))
    report = {}
    for full, (a, b) in d.items():
        name = ALIAS.get(full, full.replace('.ymxr', ''))
        L = a['L']
        for run, which in ((a, 'plain'), (b, 'following')):
            stream(run, '%s/out/%s_%s.writes' % (D, name, which))
        eps = episodes(a, b)
        writes = [ep for ep in eps if ep['writes']]
        total = min(a['frames'], b['frames']) * L
        r = dict(name=full, episodes=[(ep['first'], ep['writes'][:1] + ep['writes'][-1:],
                                       ep['conv']) for ep in writes])
        if writes:
            ep = next((x for x in writes if x['writes'][0] * L >= MFP), writes[0])
            f0 = ep['writes'][0]
        else:
            fa = sorted({x['f'] for x in a['reads'] if x['a'] != x['b'] and x['kind'] != 'rmw'})
            f0 = next((f for f in fa if f * L >= MFP), fa[0] if fa else 0)
        start = max(0.0, f0 * L - MFP)
        end = min(total, f0 * L + 2 * MFP)
        r['short'] = pair(name, a, b, f0, start, end, str(f0))
        r['short']['frame'] = f0
        r['short']['inside'] = [ep['writes'] for ep in writes
                                if start <= ep['writes'][0] * L < end]
        if writes:
            r['long'] = pair(name, a, b, 0, 0.0, min(total, 10 * MFP), '0_10s')
            r['long']['inside'] = [(ep['writes'][0], ep['writes'][-1]) for ep in writes
                                   if ep['writes'][0] * L < 10 * MFP]
        report[name] = r
        s = r['short']
        print('%-36s %-28s peak %.4f rms %.5f (plain %.4f) loud %s..%s ms (%d ms) spec %.3f %s' % (
            name, s['file'], s['peak'], s['rms'], s['rms_plain'], s['first_ms'], s['last_ms'],
            s['loud_ms'], s['spec_max'], s['spec_ms']), flush=True)
        if 'long' in r:
            s = r['long']
            print('%-36s %-28s peak %.4f rms %.5f (plain %.4f) loud %d ms spec %.3f' % (
                '', s['file'], s['peak'], s['rms'], s['rms_plain'], s['loud_ms'], s['spec_max']))
    json.dump(report, open(sys.argv[2], 'w'), indent=1)


if __name__ == '__main__':
    main()
