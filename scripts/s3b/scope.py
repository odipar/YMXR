"""Each tune's effects byte and whether the buffered rig plays it: usage scope.py tune..."""
import sys
sys.path.insert(0, '/private/tmp/claude-504/s/030295990810/scratchpad/s3b/tools')
from common import *
for p in sys.argv[1:]:
    try:
        r = info(p)
    except Exception as e:
        print('%-44s %s' % (os.path.basename(p)[:44], str(e)[:60])); continue
    if r is None:
        print('%-44s binder rejects' % os.path.basename(p)[:44]); continue
    file, bound, tune = r
    print('%-44s effects %s %s' % (os.path.basename(p)[:44], format(tune.effects, '08b'),
          'in' if not tune.effects & 0xD0 else ('map' if not tune.effects & 0xD0 & ~0x20 else 'out')))
