"""The patterns of ~/git/DTX/STRUCK.md over a file's lowered prose."""
import re, sys, os
lines = open(os.path.expanduser('~/git/DTX/STRUCK.md')).read().split('\n')
pats, i = [], 0
while i < len(lines):
    l = lines[i]
    if l and not l.startswith((' ', '#', 'in:', 'not:')) and i + 1 < len(lines) and lines[i + 1].startswith('    ') \
            and not lines[i + 1].strip().startswith(('in:', 'not:')):
        name, body = l, []
        i += 1
        while i < len(lines) and lines[i].startswith('    ') and not lines[i].strip().startswith(('in:', 'not:')):
            body.append(lines[i].strip()); i += 1
        try:
            pats.append((name, re.compile(''.join(body))))
        except re.error:
            pass
        continue
    i += 1
for f in sys.argv[1:]:
    text = open(f).read().lower()
    for n, line in enumerate(text.split('\n'), 1):
        for name, p in pats:
            for m in p.finditer(line):
                print('%s:%d: %s: %r' % (os.path.basename(f), n, name, line[max(0, m.start() - 25):m.end() + 15]))
