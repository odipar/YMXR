"""The plain core twice under the rig's Timers, as defer2.py runs it: run A
as it is, run B with each frame-time read where following (RULES) answers
otherwise forced to following's answer. Usage: forcecmp.py frames tune...
Per tune: the reads forced, and the play calls and ticks whose chip writes
differ between the runs."""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import defer2 as d2

def events(path, frames, force):
    d2.FORCE = force
    r = d2.run(path, frames)
    if r is None:
        return None, None
    return list(d2.EVENTS), list(d2.FORCED)

frames = int(sys.argv[1])
for p in sys.argv[2:]:
    name = os.path.basename(p)
    try:
        a, _ = events(p, frames, False)
        b, forced = events(p, frames, True)
    except Exception as ex:
        print(json.dumps(dict(name=name, error=repr(ex)[:200])), flush=True)
        continue
    if a is None:
        print(json.dumps(dict(name=name, error='init')), flush=True)
        continue
    # compare play calls and ticks by frame
    def by_frame(ev):
        out = {}
        for kind, f, k, psg, mfp in ev:
            out.setdefault(f, []).append((kind, k, psg, mfp))
        return out
    A, B = by_frame(a), by_frame(b)
    diff = [f for f in sorted(set(A) | set(B)) if A.get(f) != B.get(f)]
    psgdiff = [f for f in sorted(set(A) | set(B))
               if [x[2] for x in A.get(f, [])] != [x[2] for x in B.get(f, [])]]
    print(json.dumps(dict(name=name, rules=d2.RULES, frames=len(A), forced=len(forced),
                          forced_at=sorted({(k, e, f) for k, e, f, _ in forced})[:8],
                          frames_differ=len(diff), chip_frames_differ=len(psgdiff),
                          first=psgdiff[:8])), flush=True)
