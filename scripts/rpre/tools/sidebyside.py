"""Two logs of -split side by side, main's and the tree's: a markdown row
of each tune of the tree's log, the plain call, the advance and the play
call on average and at most, main / tree where they differ.
sidebyside.py MAIN.log TREE.log"""
import re
import sys

ROW = re.compile(r"^\| ([^|]+) \| (plain|-[^|]+) \|((?: [\d,]+ \|){7})$", re.M)


def rows(path):
    text = open(path).read()
    f = re.search(r"^F: (\d+)", text, re.M)
    return ({m.group(1): [int(x.replace(",", "")) for x in m.group(3).split("|") if x.strip()]
             for m in ROW.finditer(text)}, f.group(1) if f else "-")


(main, fm), (tree, ft) = rows(sys.argv[1]), rows(sys.argv[2])


def cell(a, b):
    if a is None:
        return "{:,}".format(b)
    return "{:,}".format(b) if a == b else "{:,} / {:,}".format(a, b)


print("| tune | plain, avg | most | advance, avg | most | play, avg | most |")
print("|---|--:|--:|--:|--:|--:|--:|")
for name, n in tree.items():
    o = main.get(name, [None] * 7)
    # columns: frames, plain avg, plain most, play avg, play most, adv avg, adv most
    print("| %s | %s |" % (name, " | ".join(cell(o[i], n[i]) for i in (1, 2, 5, 6, 3, 4))))
print("\nF: main %s, tree %s" % (fm, ft))
