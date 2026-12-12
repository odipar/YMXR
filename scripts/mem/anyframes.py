"""The packed ring of tree-packed on random frames up to FRAME_MAX: the
least frames ahead after each refill on 5 FRAME_MAX and on two smaller
rings. anyframes.py"""
import random, sys
sys.argv=["x","/dev/null","/dev/null"]
src=open("/Users/rapido/git/YMXR-473-work/mem/tools/ringsim.py").read().split("print(\"%-44s")[0]
exec(src)
fm=1116
worst=99
random.seed(1)
for trial in range(3000):
    mode=trial%3
    if mode==0: sizes=[random.randrange(40,fm+1,2) for _ in range(400)]
    elif mode==1: sizes=[random.choice([40,fm,fm-2,fm//2,fm//2+2,fm//3*2]) for _ in range(400)]
    else: sizes=[random.choice([40,42,fm-40,fm]) for _ in range(400)]
    c=run(sizes,fm,5*fm)
    m=min(x for x,n in c if n<len(sizes))
    worst=min(worst,m)
print("least frames ahead on 5 FRAME_MAX:", worst)
for R in (5*fm-2, 4*fm+2):
    w=99
    for trial in range(1000):
        sizes=[random.choice([40,fm,fm-2,fm//2]) for _ in range(300)]
        c=run(sizes,fm,R); w=min(w,min(x for x,n in c if n<len(sizes)))
    print(R, w)
