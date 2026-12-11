import json, sys
for f in sys.argv[1:]:
    print('==', f.split('/')[-1])
    for l in open(f):
        d = json.loads(l)
        if 'error' in d:
            print('%-48s ERR %s' % (d['name'][:48], d['error'][:60])); continue
        ex = d['exact']; st = d['starts']
        perf = sum(1 for s in st if s.get('end', [None])[0] == 'performed'); ok = sum(1 for s in st if s.get('ok'))
        if not ex and not st: continue
        print('%-48s %s starts %d perf %d ok %d lost %s' % (d['name'][:48], ' '.join('%s %d/%d/%d' % (k, v['reads'], v['differ'], v['unknown']) for k, v in ex.items()), len(st), perf, ok, d['lost']))
