"""Read prof7.py's pickle against the listings: usage an7.py pickle
buffered.lst plain.lst [by]. by is 'label' (default) or 'ins'. Prints per
class of frame the average cycles a frame of each call by region, and
then the difference of the buffered advance and play over the plain call
per class and over every frame."""
import sys, re, pickle, collections

def listing(path):
    text, label = {}, {}
    pending = []
    glob = ''
    for line in open(path, errors='replace'):
        m = re.match(r'^\s*(\d+\s+)?([0-9A-F]{8})\s+([0-9A-Fx]+)\s+[@\-]?\s?(.*)$', line)
        if m and len(m.group(2)) == 8:
            src = m.group(4).rstrip()
            a = int(m.group(2), 16)
            lm = re.match(r'^\s*([A-Za-z_.][\w.~]*):', src)
            if lm:
                pending.append(lm.group(1))
            for n in pending:
                if n.startswith('.'):
                    n = glob + n
                else:
                    glob = n
                label.setdefault(a, n)
            pending = []
            text.setdefault(a, src[:100])
            continue
        m = re.match(r'^\s*(\d+\s+)?\s*[@]?\s*([A-Za-z_.][\w.~]*):', line)
        if m and not re.match(r'^\s*\d+\s+[0-9A-F]{8}', line):
            src = line
            lm = re.search(r'([A-Za-z_.][\w.~]*):', line)
            if lm and ';' not in line[:lm.start()]:
                pending.append(lm.group(1))
    return text, label

def regions(label, text):
    at = sorted(label)
    return at, [label[a] for a in at], max(text) + 8

import bisect
def region_of(pc, code, at, names, coarse, end):
    if pc >= code + end and pc < code + 0x40000:
        return '<image>'
    if pc < code or pc >= code + 0x10000:
        return '<slot code>'
    off = pc - code
    i = bisect.bisect_right(at, off) - 1
    if i < 0:
        return '?'
    n = names[i]
    if coarse:
        n = n.split('.')[0]
    return n

d = pickle.load(open(sys.argv[1], 'rb'))
bt, bl = listing(sys.argv[2])
pt, pl = listing(sys.argv[3])
by = sys.argv[4] if len(sys.argv) > 4 else 'label'
coarse = by == 'glob'
code = d['code']
ba, bn, be = regions(bl, bt)
pa, pn, pe = regions(pl, pt)
classes = d['classes']

def table(cnt, n, at, names, text, ins, end):
    r = collections.Counter()
    for pc, c in cnt.items():
        if ins:
            off = pc - code
            k = '%5x %s' % (off, text.get(off, '?')) if code <= pc < code + end else ('<image>' if pc < code + 0x40000 else '<slot> %x' % pc)
        else:
            k = region_of(pc, code, at, names, coarse, end)
        r[k] += c
    return {k: v / n for k, v in r.items()}

sel = None
if len(sys.argv) > 5:
    sel = eval(sys.argv[5])
for key in sorted(classes):
    if sel is not None and key not in sel:
        continue
    k = classes[key]
    n = k['n']
    print('==== class', key, 'frames', n)
    for name, at, names, text, end in (('plain', pa, pn, pt, pe), ('adv', ba, bn, bt, be), ('play', ba, bn, bt, be)):
        t = table(k[name], n, at, names, text, by == 'ins', end)
        tot = sum(t.values())
        print('  -- %s %.0f' % (name, tot))
        for r, v in sorted(t.items(), key=lambda x: -x[1])[:int(__import__('os').environ.get('TOP', '25'))]:
            print('     %8.1f  %s' % (v, r))
fr = d['frames']
print('frames', len(fr))
tot = collections.Counter()
for f, p, a, b, s, m in fr:
    tot[(s, m)] += a + b - p
for key in sorted(tot):
    print(key, classes[key]['n'], 'over plain a frame %.0f, share of the average %.1f' % (
        tot[key] / classes[key]['n'], tot[key] / len(fr)))
print('average over plain %.1f' % (sum(tot.values()) / len(fr)))

# the difference by region, buffered (advance and play) less plain, per
# class and over every frame
if __import__('os').environ.get('DIFF'):
    allf = len(fr)
    over = collections.Counter()
    for key in sorted(classes):
        k = classes[key]
        n = k['n']
        a = table(k['adv'], n, ba, bn, bt, False, be)
        b = table(k['play'], n, ba, bn, bt, False, be)
        p = table(k['plain'], n, pa, pn, pt, False, pe)
        diff = collections.Counter()
        for r, v in a.items():
            diff['A ' + r] += v
        for r, v in b.items():
            diff['P ' + r] += v
        for r, v in p.items():
            diff['A ' + r] -= v
        for r, v in diff.items():
            over[r] += v * n / allf
        print('==== diff class', key, 'frames', n, 'total %.0f' % sum(diff.values()))
        for r, v in sorted(diff.items(), key=lambda x: -abs(x[1]))[:int(__import__('os').environ.get('TOP', '25'))]:
            if abs(v) >= 0.5:
                print('     %8.1f  %s' % (v, r))
    print('==== diff over every frame, total %.1f' % sum(over.values()))
    for r, v in sorted(over.items(), key=lambda x: -abs(x[1]))[:60]:
        if abs(v) >= 0.2:
            print('     %8.1f  %s' % (v, r))

def category(side, r):
    g = r.split('.')[0]
    if r in ('<image>', '<slot code>'):
        return side + ' ' + r
    if re.match(r'^[cq]_\d+$', g) or g in ('ymxr_frame', 'ymxr_regs', 'ymxr_noise', 'ymxr_played'):
        return side + ' columns and registers'
    if g.startswith('ymxr_tick') and g[9:10].isdigit():
        return side + ' effect paths'
    if g in ('ymxr_etick', 'ymxr_esquare', 'ymxr_erow', 'ymxr_eone', 'ymxr_eat'):
        return side + ' start emitters (' + g + ')'
    if g.startswith('ymxr_m') or g == 'ymxr_bmodel':
        return side + ' model'
    if g in ('ymxr_pt', 'ymxr_pt0', 'ymxr_ps', 'ymxr_ps0', 'ymxr_pw', 'ymxr_pw0', 'ymxr_pw1', 'ymxr_pwc0', 'ymxr_pwend', 'ymxr_pone', 'ymxr_prow', 'ymxr_pcd'):
        return side + ' writers (' + g + ')'
    if r.startswith('ymxr_bfr2.back') or r.startswith('ymxr_bfr2.end'):
        return side + ' register block to chip'
    return side + ' head/tail (' + g + ')'

if __import__('os').environ.get('CAT'):
    allf = len(fr)
    over = collections.Counter()
    for key in sorted(classes):
        k = classes[key]
        n = k['n']
        diff = collections.Counter()
        for side, name, at, names, text, end, sign in (('A', 'adv', ba, bn, bt, be, 1), ('P', 'play', ba, bn, bt, be, 1), ('A', 'plain', pa, pn, pt, pe, -1)):
            for r, v in table(k[name], n, at, names, text, False, end).items():
                c = category(side, r)
                if sign < 0 and c.startswith('A head/tail'):
                    c = 'A head/tail (plain)'
                if sign < 0 and c == 'A register block to chip':
                    c = 'A columns and registers'
                diff[c] += sign * v
        for r, v in diff.items():
            over[r] += v * n / allf
        print('==== category class', key, 'frames', n, 'total %.0f' % sum(diff.values()))
        for r, v in sorted(diff.items(), key=lambda x: -abs(x[1])):
            if abs(v) >= 0.5:
                print('     %8.1f  %s' % (v, r))
    print('==== category over every frame, total %.1f' % sum(over.values()))
    for r, v in sorted(over.items(), key=lambda x: -abs(x[1])):
        if abs(v) >= 0.2:
            print('     %8.1f  %s' % (v, r))
