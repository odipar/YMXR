"""Timer C under Hatari against the video frame: from each trace of
clocks.sh, the Timer C setting, its timeouts' positions in the frame
(video_cyc less the pending cycles), and a least-squares fit of
    position = a + k * T - wraps * L
over the last 600 timeouts: T the timer's period and L the frame, both in
the CPU cycles video_cyc counts. The MFP timer cycles a frame are then
period_mfp * L / T, period_mfp = prescaler x count."""
import re
import sys

P = [0, 4, 10, 16, 50, 64, 100, 200]
LINE = re.compile(r"handler=6 data=(\d+) ctrl=(\d+) timer_cyc=(\d+) pending_cyc=(-?\d+) "
                  r"video_cyc=(\d+) .*first=(true|false)")
VBL = re.compile(r"^VBL (\d+) video_cyc=(\d+)")


def solve(rows):
    """Least squares of y = a + b*x1 + c*x2: (a, b, c)."""
    n = len(rows)
    s = [[0.0] * 3 for _ in range(3)]
    t = [0.0] * 3
    for y, x1, x2 in rows:
        v = (1.0, x1, x2)
        for i in range(3):
            t[i] += v[i] * y
            for j in range(3):
                s[i][j] += v[i] * v[j]
    # Gaussian elimination
    m = [s[i] + [t[i]] for i in range(3)]
    for i in range(3):
        p = max(range(i, 3), key=lambda r: abs(m[r][i]))
        m[i], m[p] = m[p], m[i]
        for r in range(3):
            if r != i:
                f = m[r][i] / m[i][i]
                m[r] = [m[r][k] - f * m[i][k] for k in range(4)]
    return [m[i][3] / m[i][i] for i in range(3)]


for path in sys.argv[1:]:
    wraps, seen = 0, -1
    pts = []
    setting = None
    for line in open(path):
        v = VBL.match(line)
        m = LINE.search(line)
        cyc = int(v.group(2)) if v else int(m.group(5)) if m else None
        if cyc is None:
            continue
        if cyc < seen:
            wraps += 1
        seen = cyc
        if m and m.group(6) == "false":
            data, ctrl, timer = int(m.group(1)), int(m.group(2)), int(m.group(3))
            if setting != (data, ctrl, timer):
                setting = (data, ctrl, timer)
                pts = []                # the setting changed: start again
            pts.append((cyc - int(m.group(4)) / 256.0, wraps))
    pts = pts[-600:]
    rows = [(y, k, -w) for k, (y, w) in enumerate(pts)]
    a, T, L = solve(rows)
    worst = max(abs(y - (a + k * T - w * L)) for k, (y, w) in enumerate(pts))
    data, ctrl, timer = setting
    mfp = timer * L / T
    print("%-16s Timer C data %d prescaler %d (%d MFP cycles): period %.2f CPU cycles, frame "
          "%.1f CPU cycles, MFP/CPU %.6f, a frame %.1f MFP cycles, %.4f Timer C ticks a frame, "
          "fit within %.1f cycles over %d timeouts and %d frames"
          % (path.split("/")[-1][4:-4], data, P[ctrl & 7], timer, T, L, timer / T, mfp, L / T,
             worst, len(pts), pts[-1][1] - pts[0][1]))
