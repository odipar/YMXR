"""Rewrap the prose of a markdown file at 72 columns: paragraphs and list
items; tables, headings and indented code as they are. rewrap.py FILE"""
import re, sys, textwrap

path = sys.argv[1]
blocks = open(path).read().split("\n\n")
out = []
for b in blocks:
    lines = b.split("\n")
    if not b.strip() or lines[0].startswith(("|", "#", "    ")):
        out.append(b)
        continue
    items, cur = [], None
    for l in lines:
        m = re.match(r"(- |\d+\. )", l)
        if m:
            cur = [m.group(1), [l[len(m.group(1)):].strip()]]
            items.append(cur)
        elif cur is not None and l.startswith(" "):
            cur[1].append(l.strip())
        elif cur is None:
            cur = ["", [l.strip()]]
            items.append(cur)
        else:
            cur[1].append(l.strip())
    text = []
    for mark, words in items:
        w = textwrap.fill(" ".join(words), 72, initial_indent=mark,
                          subsequent_indent=" " * len(mark),
                          break_long_words=False, break_on_hyphens=False)
        text.append(w)
    out.append("\n".join(text))
open(path, "w").write("\n\n".join(out))
