"""The tunes of a buffered -map check with bit 7 of their effects (copy from
frame), their effects byte, whether they sync a voice and the rig's reason to
leave each out today."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s2d/tools')
from common import *
names = t.buffered_names([], None)
for p in names:
    if not (p.endswith('.ymxr') or p.endswith('.ym')):
        continue
    try:
        file, _ = t.convert(p, WORK)
    except t.AnotherFormat:
        continue
    bound = t.bind(file, WORK)
    if bound is None:
        continue
    tune = t.Tune(bound, WORK)
    sync = bool(bound[10] & 0x80)
    if tune.effects & 0x80 or sync:
        later = [t.BUFFERED_LATER[b - 4] for b in range(4, 8) if tune.effects >> b & 1 and b != 5]
        print('%-60s effects $%02X sync %d rows %d rate %d  %s' % (os.path.basename(p)[:60], tune.effects, sync,
              len(tune.rows) if hasattr(tune, 'rows') else -1, tune.rate, '; '.join(later)))
