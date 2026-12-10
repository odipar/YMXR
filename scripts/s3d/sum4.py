import re,sys
tot={};cnt={}
for l in open(sys.argv[1]):
    m=re.match(r'(\S+)\s+\+(\d+)\s+ran\s+(\d+) cycles\s+(\d+)',l)
    if m:
        tot[m.group(1)]=tot.get(m.group(1),0)+int(m.group(4))
        if m.group(2)=='0': cnt[m.group(1)]=int(m.group(3))
for k,v in sorted(tot.items(),key=lambda x:-x[1]): print('%-10s %6d calls %4s each %4d' % (k,v,cnt.get(k),v//max(1,cnt.get(k) or 1)))
