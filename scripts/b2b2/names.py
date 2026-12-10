import sys, re
sys.argv=['x','-map']
sys.path.insert(0,'/Users/rapido/git/YMXR-473/68k/test/emu')
import test_ymxr as t
for title, at, kinds in t.mapped_tunes():
    print(re.sub(r"[^a-z0-9]+", "-", title.lower()))
