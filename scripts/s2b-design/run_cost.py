import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2b-design')
frames = int(sys.argv[1]); paths = sys.argv[2:]
import plaincost as P
if paths == ['fixtures']:
    for title, at, kinds in P.t.mapped_tunes():
        P.run(at, 48)
else:
    for p in paths: P.run(p, frames)
