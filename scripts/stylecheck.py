"""STRUCK.md's patterns over a text file: each line that a pattern
matches, as the style check lowers prose. stylecheck.py STRUCK.md file"""
import re, sys
struck, path = sys.argv[1], sys.argv[2]
lines = open(struck).read().split("\n")
entries, rule, i = [], None, 0
while i < len(lines):
    l = lines[i]
    if l.startswith("## "):
        rule = l[3:].strip(); i += 1; continue
    if rule and l and not l.startswith(" ") and not l.startswith("#"):
        name = l.strip(); i += 1; pat = []
        while i < len(lines) and lines[i].startswith("    ") and not lines[i].strip().startswith(("in:", "not:")):
            pat.append(lines[i].strip()); i += 1
        while i < len(lines) and lines[i].startswith("    "):
            i += 1
        if pat:
            entries.append((rule, name, "".join(pat)))
        continue
    i += 1
text = open(path).read()
prose = re.sub(r"`[^`]*`", "", text)
low = " ".join(prose.lower().split())
hits = 0
for rule, name, pat in entries:
    try:
        rx = re.compile(pat)
    except re.error as e:
        print("bad pattern", name, e); continue
    for m in rx.finditer(low):
        hits += 1
        a = max(0, m.start() - 50)
        print("%s / %s: ...%s..." % (rule, name, low[a:m.end() + 30]))
print("%d entries, %d hits" % (len(entries), hits))
