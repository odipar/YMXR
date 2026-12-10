"""Build the lookup fixtures with the tree's mapped_tunes and copy the two hard ones."""
import shutil, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from common import *
out = D + '/tunes'
os.makedirs(out, exist_ok=True)
for title, at, *_ in t.mapped_tunes():
    n = os.path.basename(at)
    if 'stopped-timer-kept-by-a-start' in n or 'starts-through-a-new-mapping-with-placereset-clear-while' in n:
        shutil.copy(at, out + '/' + n)
        print(n)
