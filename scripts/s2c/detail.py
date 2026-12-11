"""Frame by frame, the writes of run A and of one variant's run B where
they differ: usage detail.py variant tune [frames]."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cutfol
v, p = sys.argv[1], sys.argv[2]
a, b = cutfol.run(p, None), cutfol.run(p, v)
print('halts A', a['halted'][:8]); print('halts B', b['halted'][:8])
print('following', b['ends'][:6], b['notes'][:6])
n = min(len(a['events']), len(b['events']))
shown = 0
for f in range(n):
    if a['events'][f] != b['events'][f] and shown < int(sys.argv[3] if len(sys.argv) > 3 else 6):
        shown += 1
        for tag, x in (('A', a), ('B', b)):
            ev = x['events'][f]
            print(f, tag, 'play', ev[0][3], [(hex(r)[-2:], v_) for r, v_ in ev[0][4]],
                  'ticks', [(k, tm, psg, [(hex(r)[-2:], v_) for r, v_ in mfp]) for _, k, tm, psg, mfp in ev[1:]])
