"""Pass 2, init.S: ymxr_cwide0 past the reach of a displacement in a
buffered core with the lookup. TREE the tree, the worktree by default."""
import os
TREE = os.environ.get('TREE', os.path.expanduser('~/git/YMXR-473'))
p = TREE + '/68k/player/init.S'
s = open(p).read()
old = '''                PIECE   countedthree_1
                lea     ymxr_cwide0(pc),a5
'''
new = '''                PIECE   countedthree_1
                .if     YMXR_BUFFERED&YMXR_MAP
                lea     ymxr_tick0(pc),a5       ; ymxr_cwide0 is past the
                adda.w  #ymxr_cwide0-ymxr_tick0,a5 ; reach of a displacement
                .else
                lea     ymxr_cwide0(pc),a5
                .endif
'''
assert s.count(old) == 1
open(p, 'w').write(s.replace(old, new))
