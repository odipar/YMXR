"""The rows of performance.md's tables of a buffered core, main's (the
first file) against the tree's (the second): a markdown line of each row
whose figures differ, main / tree for each column that moves.
compare.py MAIN.md TREE.md"""
import re
import sys

ROW = re.compile(r"^\| ([^|]+) \| (plain|-[^|]+) \|((?: [\d,]+ \|){7})$", re.M)
NAMES = ("frames", "plain avg", "plain most", "play avg", "play most", "adv avg", "adv most")


def rows(path):
    return {(m.group(1), m.group(2)): [int(x.replace(",", "")) for x in m.group(3).split("|")
                                       if x.strip()]
            for m in ROW.finditer(open(path).read())}


main, tree = rows(sys.argv[1]), rows(sys.argv[2])
print("| tune | core | figure | main | tree | tree less main |")
print("|---|---|---|--:|--:|--:|")
for key, new in tree.items():
    old = main.get(key)
    if old is None:
        print("| %s | %s | (new row) | | | |" % key)
        continue
    for name, a, b in zip(NAMES, old, new):
        if a != b:
            print("| %s | %s | %s | %s | %s | %+d |" % (key[0], key[1], name, "{:,}".format(a),
                                                       "{:,}".format(b), b - a))
