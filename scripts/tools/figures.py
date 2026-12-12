"""The rig's figures of each tune on the core the tools choose: the reads
the -ticked check counts and those answered otherwise, from the dumps."""
import os, sys, glob
sys.path.insert(0, '.')
from cmpfol import read_dump

R = '/Users/rapido/git/YMXR-473-work/tools/ref/'


def figures(path):
    head, lines, wrong, pcs = read_dump(path)
    reads = sum(1 for x in lines.values() if x['claimed'] and x['first'] not in ('-', 'w'))
    return reads, wrong


def pick(name, sets):
    for s in sets:
        p = R + s + '/' + name + '.reads'
        if os.path.exists(p):
            return p


for group, names, sets in [
        ('kit', sorted(os.path.basename(p)[:-6] for p in glob.glob(R + 'kit/*.reads')), ['plain', 'map', 'kit']),
        ('fix', sorted(os.path.basename(p)[:-6] for p in glob.glob(R + 'fix/*.reads')), ['plain', 'fix']),
        ('pz', ['p%d.ymxr' % i for i in range(1, 15)], ['pz']),
        ('z', ['z%d.ymxr' % i for i in range(1, 5)], ['z'])]:
    for name in names:
        p = pick(name, sets)
        reads, wrong = figures(p)
        first = '%d:%d' % wrong[0] if wrong else '-'
        print('%-4s %-70s %-6s %6d %4d %s' % (group, name, p.split('/')[-2], reads, len(wrong), first))
