"""The figures of buffered.md from performance.md, A buffered core, in the
style of main's figures. svgfig.py TREE"""
import sys, re, math
tree = sys.argv[1]
text = open(tree + '/doc/performance.md').read()
at = text.index('## A buffered core')
end = text.index('\n## ', at + 5)
tables, cur = [], None
for line in text[at:end].split('\n'):
    if line.startswith('| tune '):
        cur = []
        tables.append(cur)
    elif line.startswith('|---'):
        continue
    elif line.startswith('| ') and cur is not None:
        cells = [c.strip() for c in line.strip('|').split('|')]
        cur.append((cells[0], [int(c.replace(',', '')) for c in cells[2:]]))
    elif cur is not None and not line.startswith('|'):
        cur = None
# columns after the tune and the core: frames, plain avg, plain most, play avg, play most, adv avg, adv most
FRAMES, WAVG, WMAX, PAVG, PMAX, AAVG, AMAX = range(7)
BLUE, ORANGE, GREEN = '#257de0', '#f47230', '#00b894'
FONT = 'font-family="Helvetica, Arial, sans-serif"'
def txt(x, y, s, size, fill, anchor='start', bold=False):
    return ('<text x="%.1f" y="%.1f" %s font-size="%s" fill="%s" text-anchor="%s" font-weight="%s">%s</text>'
            % (x, y, FONT, size, fill, anchor, 'bold' if bold else 'normal', s))
def num(n):
    return '{:,}'.format(n)
def figure(name, title, desc, sub, rows, series, stacked=False):
    """series: (label, colour, column, word) a bar each; stacked: the bars
    after the first drawn end to end on one line."""
    lines = 2 if stacked else len(series)
    per = 11 * lines + 10
    top, left, right = 80, 232.0, 760.0
    height = top + per * len(rows) + 40
    most = max((r[s[2]] if not stacked else r[s[2]]) for _, r in rows for s in series)
    if stacked:
        most = max(most, max(sum(r[s[2]] for s in series[1:]) for _, r in rows))
    step = 10 ** int(math.log10(most))
    for m in (1, 2, 5):
        if most / (step * m) <= 6:
            step *= m
            break
    ticks = int(math.ceil(most / step))
    scale = (right - left) / (ticks * step)
    out = ['<svg xmlns="http://www.w3.org/2000/svg" width="820" height="%d" viewBox="0 0 820 %d">' % (height, height),
           '<rect width="100%" height="100%" fill="#fcfcfb"/>',
           '<title>%s</title>' % title, '<desc>%s</desc>' % desc,
           txt(12, 22, title, 13, '#0b0b0b', bold=True), txt(12, 40, sub, 10.5, '#6b6a64')]
    x = 12.0
    for label, colour, _, _ in series:
        out.append('<rect x="%g" y="50" width="12" height="9" rx="2" fill="%s"/>' % (x, colour))
        out.append(txt(x + 17, 58.5, label, 10.5, '#0b0b0b'))
        x += 17 + 6.2 * len(label) + 12
    bottom = top + per * len(rows)
    for i in range(ticks + 1):
        tx = left + i * step * scale
        out.append('<line x1="%.1f" x2="%.1f" y1="%d" y2="%d" stroke="%s" stroke-width="1"/>'
                   % (tx, tx, top, bottom, '#c2c2c2' if i == 0 else '#e7e7e7'))
        out.append(txt(tx, bottom + 14, num(i * step), 10, '#6b6a64', 'middle'))
    out.append(txt((left + right) / 2, bottom + 28, '68000 cycles', 10, '#6b6a64', 'middle'))
    def bar(x0, y, w, colour, tip, rounded=True):
        w = max(w, 0.5)
        if rounded and w > 4:
            return ('<path d="M%.1f,%.1fh%.1fa4,4 0 0 1 4,4v1.0a4,4 0 0 1 -4,4h-%.1fz" fill="%s"><title>%s</title></path>'
                    % (x0, y, w - 4, w - 4, colour, tip))
        return ('<path d="M%.1f,%.1fh%.1fv9.0h-%.1fz" fill="%s"><title>%s</title></path>'
                % (x0, y, w, w, colour, tip))
    for k, (tune, r) in enumerate(rows):
        y0 = top + per * k + 6
        out.append(txt(left - 8, y0 + 13.5, tune, 10.5, '#0b0b0b', 'end'))
        if stacked:
            label, colour, col, word = series[0]
            out.append(bar(left, y0, r[col] * scale, colour, '%s: %s, %s %s cycles' % (tune, label, word, num(r[col]))))
            x0 = left
            for j, (label, colour, col, word) in enumerate(series[1:]):
                w = r[col] * scale
                out.append(bar(x0, y0 + 11, w, colour, '%s: %s, %s %s cycles' % (tune, label, word, num(r[col])),
                               rounded=(j == len(series) - 2)))
                x0 += w + 2
        else:
            for j, (label, colour, col, word) in enumerate(series):
                out.append(bar(left, y0 + 11 * j, r[col] * scale, colour,
                               '%s: %s, %s %s cycles' % (tune, label, word, num(r[col]))))
    out.append('</svg>')
    open(tree + '/doc/buffered/' + name, 'w').write('\n'.join(out) + '\n')
eleven, kit = tables[0], tables[1]
n = len(eleven)
figure('1-play-call-at-most.svg', 'The costliest play call on the %s tunes' % ('eleven' if n == 11 else n),
       'Horizontal bars of the play call at most, without the ring and on the buffered core, for each of the tunes under ym/test.',
       '68000 cycles at most over 3,000 frames, YMXR_sndh.bin against YMXR_sndh-buf.bin (performance.md, A buffered core)',
       eleven, [('without the ring', BLUE, WMAX, 'at most'), ('the buffered play call', ORANGE, PMAX, 'at most')])
figure('2-frame-on-average.svg', 'A frame on average on the %s tunes' % ('eleven' if n == 11 else n),
       'For each tune, a bar of the play call without the ring, and a bar of the buffered play call followed by the advance, on average.',
       '68000 cycles on average over 3,000 frames, YMXR_sndh.bin against YMXR_sndh-buf.bin (performance.md, A buffered core)',
       eleven, [('without the ring', BLUE, WAVG, 'on average'), ('the buffered play call', ORANGE, PAVG, 'on average'),
                ('the advance', GREEN, AAVG, 'on average')], stacked=True)
figure('3-kit-play-call.svg', 'The play call on seven tunes of the conformance kit',
       'Horizontal bars of the play call on average, without the ring and on the buffered core, for seven tunes of the conformance kit under -defer -map.',
       '68000 cycles on average, YMXR_sndh-defer-map.bin against YMXR_sndh-defer-map-buf.bin (performance.md, A buffered core)',
       kit, [('without the ring', BLUE, WAVG, 'on average'), ('the buffered play call', ORANGE, PAVG, 'on average')])
print('figures written')
