"""Each refollow's halt against the handlers' halts of run A."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cutfol
for p in sys.argv[1:]:
    a = cutfol.run(p, None)
    b = cutfol.run(p, 'recut')
    print(os.path.basename(p), 'A halts', sorted(h[2] for h in a['halted']))
    for n in b['notes']:
        print('   ', n)
