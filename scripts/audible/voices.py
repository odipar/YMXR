"""Each voice of a tune's two runs rendered alone over [from, to) s, and
per voice the spans where the waveforms differ (10 ms blocks over -60 dBFS)
and where the magnitude spectra of 2,048-sample windows differ by more than
10% of the plain window's (a difference of phase alone stays under it).
Usage: voices.py name from to"""
import sys, os, subprocess
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from render import samples, D, MFP, RATE

def spans(flags, step_ms, width_ms=0):
    out, s = [], None
    for i, x in enumerate(flags):
        if x and s is None:
            s = i
        if not x and s is not None:
            out.append((s * step_ms, (i - 1) * step_ms + width_ms + step_ms)); s = None
    if s is not None:
        out.append((s * step_ms, (len(flags) - 1) * step_ms + width_ms + step_ms))
    return out

name, lo, hi = sys.argv[1], float(sys.argv[2]), float(sys.argv[3])
for v in range(3):
    w = {}
    for which in ('plain', 'following'):
        out = '%s/tmp/%s_v%d_%s.wav' % (D, name, v, which)
        subprocess.run([D + '/render/bin/render', '%s/out/%s_%s.writes' % (D, name, which), out,
                        str(lo * MFP), str(hi * MFP), str(RATE), str(1 << v)], check=True)
        w[which] = samples(out)
        os.remove(out)
    a, b = w['plain'], w['following']
    n = min(len(a), len(b)); a, b = a[:n], b[:n]
    d = b - a
    blk = RATE // 100
    k = n // blk
    rms = np.sqrt((d[:k * blk].reshape(k, blk) ** 2).mean(axis=1))
    win, hop = 2048, 441
    h = np.hanning(win)
    sd = []
    for s in range(0, n - win, hop):
        sa = np.abs(np.fft.rfft(a[s:s + win] * h)); sb = np.abs(np.fft.rfft(b[s:s + win] * h))
        sd.append(np.sqrt(((sb - sa) ** 2).sum() / max(1e-12, (sa ** 2).sum() + (sb ** 2).sum())))
    sd = np.array(sd)
    print('voice %s: plain rms %.4f, diff peak %.4f rms %.5f; waveform differs %s' % (
        'ABC'[v], np.sqrt((a ** 2).mean()), np.abs(d).max(), np.sqrt((d ** 2).mean()),
        [(round(lo * 1000 + x), round(lo * 1000 + y)) for x, y in spans(rms > 1e-3, 10)][:12]))
    print('         spectra differ >10%%: %s' % [(round(lo * 1000 + x), round(lo * 1000 + y)) for x, y in spans(sd > 0.1, 10, 46)][:12])
