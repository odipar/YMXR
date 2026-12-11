"""cutnames.py: the paths of the deferring cut cases, one a line."""
import sys, os
sys.path.insert(0, os.path.dirname(__file__))
from common import *
for title, at, deferred in t.cut_cases():
    if deferred:
        print(at)
