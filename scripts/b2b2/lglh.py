# Ad-hoc tune: counted sources of three columns on setVoiceA and
# setBuzzer through a transformation, a remap, a place's reset and a
# remap from the identity, on two effects. lglh.py voicecol buzzcol
import sys, os, shutil
vc, bc = int(sys.argv[1]), int(sys.argv[2])
sys.argv = ['x', '-map']
sys.path.insert(0, '/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
V15 = [k for k in range(16)]
V10 = [k * 10 // 15 for k in range(16)]
shape = [8 + (k & 7) for k in range(16)]
shape2 = [15 - (k & 7) for k in range(16)]
voice = ("voice A", [[0, 1, 15], [128, 1, 12], [0, 2, 9], [128, 2, 6]], 0)
buzz = ("buzzer", [[0, 2, 8], [128, 3, 10], [0, 5, 12], [64, 8, 14]], 0)
def start(source, target, mapping, tr=1, pr=1):
    return ("start", source, target, 50, 100, tr, pr, 0, mapping)
timers = {"A": {0: start(1, 17, [0, 0, 1]), 6: ("remap", [0, 0, 2]), 9: ("retune", 50, 100, 0, 1),
                12: ("remap", 0), 15: start(1, 17, [0, 0, 1], tr=0, pr=0), 18: ("remap", [0, 0, 1]),
                21: ("retune", 50, 100, 0, 1)},
          "B": {0: start(2, 21, [0, 0, 3]), 6: ("remap", [0, 0, 4]), 9: ("retune", 50, 100, 0, 1),
                12: ("remap", 0), 15: start(2, 21, [0, 0, 3], tr=0, pr=0), 18: ("remap", [0, 0, 3]),
                21: ("retune", 50, 100, 0, 1)}}
tune = t.effects_tune("counted sources of three columns", 24, [voice, buzz], timers,
                      transformations=[("V15", V15), ("V10", V10), ("shape", shape), ("shape2", shape2)])
at, version = t.built("lglh", tune)
file = open(at, "rb").read()
file = t.reformed(file, {1: (vc, True), 2: (bc, True)})
out = os.path.join(os.environ["OUTDIR"], "lglh.ymxr")
open(out, "wb").write(file)
print(out, version)
