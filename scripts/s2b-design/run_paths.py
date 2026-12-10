import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2b-design')
paths = sys.argv[2:]
frames = int(sys.argv[1])
import paths as P
for p in paths:
    n, area, falls, agg = P.run(p, frames)
    print(p.split('/')[-1], 'frames', n, 'falls', falls)
    print('   ', sorted(agg.items()))
