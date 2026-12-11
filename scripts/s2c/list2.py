import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
for name in ('copy_cases',):
    for item in getattr(t, name)():
        title, at = item[0], item[1]
        r = info(at)
        if r:
            print('%02X' % r[2].effects, name, title[:70])
