"""Section by section, whether the numbers of two logs match: same.py a b."""
import sys, re
def nums(p):
    out = []
    for l in open(p):
        if l.startswith('=='): out.append([l.strip()])
        elif out and not l.startswith("the run's files"): out[-1].append(re.findall(r'\d+', l))
    return out
for x, y in zip(nums(sys.argv[1]), nums(sys.argv[2])):
    print(x[0], 'same' if x[1:] == y[1:] else 'DIFF')
