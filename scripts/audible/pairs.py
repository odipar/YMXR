"""The WAV pairs for listening, out of forced.py's runs (render.py's write
streams), and their measures as JSON. Usage: pairs.py forced.pickle out.json

Per hard tune a pair <tune>_f<frame>_plain.wav and _following.wav from
1.5 s before frame <frame> (0 at the earliest) to 2 s after it: <frame> the
first frame whose writes differ, or where no write differs the first frame
with a read where following differs. Where writes differ, a pair of the
first 10 s (<tune>_long_*) and a pair of the affected voice alone
(<tune>_f<frame>_voice<V>_*). 44.1 kHz, 16 bits, one channel, no gain."""
import sys, os, json, pickle, subprocess
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from analyze import episodes
from render import ALIAS, D, MFP, RATE, stream, samples

VOICE = {'deferred': 0, 'sync': 2}


def spans(flags, step_ms, width_ms=0):
    out, s = [], None
    for i, x in enumerate(list(flags) + [False]):
        if x and s is None:
            s = i
        if not x and s is not None:
            out.append((s * step_ms, (i - 1) * step_ms + step_ms + width_ms))
            s = None
    return out


def measure(a, b):
    n = min(len(a), len(b))
    a, b = a[:n], b[:n]
    d = b - a
    blk = RATE // 100
    k = n // blk
    rms = np.sqrt((d[:k * blk].reshape(k, blk) ** 2).mean(axis=1))
    win, hop = 2048, 441
    h = np.hanning(win)
    sd = []
    for s in range(0, n - win, hop):
        sa = np.abs(np.fft.rfft(a[s:s + win] * h))
        sb = np.abs(np.fft.rfft(b[s:s + win] * h))
        sd.append(np.sqrt(((sb - sa) ** 2).sum() / max(1e-12, (sa ** 2).sum() + (sb ** 2).sum())))
    wave_spans = spans(rms > 1e-3, 10)
    spec_spans = spans(np.array(sd) > 0.1, 10, 46)
    inside = np.concatenate([d[int(x * RATE / 1000):int(y * RATE / 1000)] for x, y in wave_spans]) \
        if wave_spans else np.zeros(1)
    return dict(identical=bool(np.array_equal(a, b)), seconds=n / RATE,
                peak_plain=float(np.abs(a).max()), peak_following=float(np.abs(b).max()),
                rms_plain=float(np.sqrt((a ** 2).mean())),
                peak=float(np.abs(d).max()), rms=float(np.sqrt((d ** 2).mean())),
                rms_where=float(np.sqrt((inside ** 2).mean())),
                wave_ms=wave_spans, spec_ms=spec_spans)


def pair(name, stem, start, end, mask=7):
    files = {}
    for which in ('plain', 'following'):
        files[which] = '%s/out/%s_%s.wav' % (D, stem, which)
        subprocess.run([D + '/render/bin/render', '%s/out/%s_%s.writes' % (D, name, which),
                        files[which], '%.3f' % start, '%.3f' % end, str(RATE), str(mask)],
                       check=True)
    m = measure(samples(files['plain']), samples(files['following']))
    m.update(stem=stem, start_s=start / MFP, end_s=end / MFP)
    return m


def main():
    d = pickle.load(open(sys.argv[1], 'rb'))
    report = {}
    for full, (a, b) in d.items():
        name = ALIAS.get(full, full.replace('.ymxr', ''))
        L = a['L']
        for run, which in ((a, 'plain'), (b, 'following')):
            stream(run, '%s/out/%s_%s.writes' % (D, name, which))
        total = min(a['frames'], b['frames']) * L
        eps = [ep for ep in episodes(a, b) if ep['writes']]
        reads = sorted({x['f'] for x in a['reads'] if x['a'] != x['b'] and x['kind'] != 'rmw'})
        f0 = eps[0]['writes'][0] if eps else reads[0]
        start, end = max(0.0, f0 * L - 1.5 * MFP), min(total, f0 * L + 2 * MFP)
        r = dict(tune=full, frame=f0, frame_s=f0 * L / MFP, rate=a['rate'],
                 episodes=[(ep['writes'][0], ep['writes'][-1], ep['conv']) for ep in eps],
                 reads=reads[:40])
        r['short'] = pair(name, '%s_f%d' % (name, f0), start, end)
        if eps:
            r['long'] = pair(name, '%s_long' % name, 0.0, min(total, 10 * MFP))
            v = VOICE[name]
            r['voice'] = 'ABC'[v]
            r['solo'] = pair(name, '%s_f%d_voice%s' % (name, f0, 'ABC'[v]), start, end, 1 << v)
        report[name] = r
        s = r['short']
        print('%-36s f%-4d %5.2f..%5.2f s identical %s peak %.4f rms %.5f plain rms %.4f wave %s spec %s' % (
            name, f0, s['start_s'], s['end_s'], s['identical'], s['peak'], s['rms'],
            s['rms_plain'], s['wave_ms'][:4], s['spec_ms'][:4]), flush=True)
    json.dump(report, open(sys.argv[2], 'w'), indent=1)


if __name__ == '__main__':
    main()
