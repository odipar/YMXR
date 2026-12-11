"""rewrap.py FILE FIRSTLINE...: rewrap the comment paragraph that starts
with the line FIRSTLINE (exact text) up to the next code or blank line,
to 73 columns."""
import sys, textwrap
p = sys.argv[1]
lines = open(p).read().split('\n')
for first in sys.argv[2:]:
    i = lines.index(first)
    j = i
    while j < len(lines) and lines[j].startswith('; ') and lines[j] != ';':
        j += 1
    text = ' '.join(l[2:] for l in lines[i:j])
    new = ['; ' + l for l in textwrap.wrap(text, 71, break_on_hyphens=False, break_long_words=False)]
    lines[i:j] = new
open(p, 'w').write('\n'.join(lines))
