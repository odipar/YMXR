"""Replace old by new in a file, then rewrap at 74 columns from the line
the change begins on, until the lines meet the old ones again or the
paragraph ends: python3 rewrap.py FILE OLD NEW, OLD and NEW files. A
paragraph ends at a blank line or a line that begins a table or a list
item."""
import sys, re
path, old, new = sys.argv[1], open(sys.argv[2]).read(), open(sys.argv[3]).read()
old, new = old.rstrip('\n'), new.rstrip('\n')
WIDTH = 74
s = open(path).read()
assert s.count(old) == 1, ('count', s.count(old))
at = s.index(old)
start = s.rfind('\n', 0, at) + 1

def paragraph(text, start):
    lines = text[start:].split('\n')
    out = []
    for i, line in enumerate(lines):
        if i and (line.strip() == '' or line.startswith('|')
                  or re.match(r'\s*([-*]|\d+\.) ', line)):
            break
        out.append(line)
    return out

before = paragraph(s, start)
t = s[:at] + new + s[at + len(old):]
after = paragraph(t, start)
indent = re.match(r'\s*', after[0]).group(0)
marker = re.match(r'\s*([-*]|\d+\.) ', after[0])
rest = (re.match(r'\s*', before[1]).group(0) if len(before) > 1
        else ' ' * len(marker.group(0)) if marker else indent)
words = ' '.join(l.strip() for l in after).split(' ')
tails = {}
for k in range(1, len(before)):
    tails[tuple(' '.join(l.strip() for l in before[k:]).split(' '))] = k
out, i = [], 0
while i < len(words):
    line = (indent if not out else rest) + words[i]
    i += 1
    while i < len(words) and len(line) + 1 + len(words[i]) <= WIDTH:
        line += ' ' + words[i]
        i += 1
    out.append(line)
    k = tails.get(tuple(words[i:]))
    if k is not None:
        out += before[k:]
        break
t = t[:start] + '\n'.join(out) + t[start + len('\n'.join(after)):]
open(path, 'w').write(t)
print('\n'.join(out))
