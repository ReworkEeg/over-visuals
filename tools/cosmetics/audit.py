import json, os, sys, base64, io, hashlib, re, collections
from PIL import Image
COS = sys.argv[1]
idx = json.load(open(os.path.join(COS, 'index.json')))
res = []
for e in idx:
    probs = []; info = {}
    if e['src'] == 'zenith':
        for f in e['f']:
            p = os.path.join(COS, f)
            try:
                d = json.load(open(p))
            except Exception as ex:
                probs.append('json'); continue
            cubes = sum(len(b.get('cubes', [])) for b in d.get('bones', []))
            info['cubes'] = cubes
            if cubes == 0: probs.append('empty')
            png = p[:-5] + '.png'
            if not os.path.exists(png): probs.append('notex')
            else:
                im = Image.open(png).convert('RGBA')
                if im.getextrema()[3][1] < 10: probs.append('transparent')
            info['hash'] = hashlib.md5(open(p, 'rb').read()).hexdigest()
    else:
        cubes = meshes = 0; mn = [1e9]*3; mx = [-1e9]*3; texok = 0; texbad = 0; h = hashlib.md5()
        for f in e['f']:
            p = os.path.join(COS, f)
            try:
                d = json.load(open(p))
            except Exception:
                probs.append('json'); continue
            for el in d.get('elements', []):
                t = el.get('type', 'cube')
                if t == 'mesh': meshes += 1; continue
                if t != 'cube' or el.get('visibility') is False: continue
                cubes += 1
                for q in (el['from'], el['to']):
                    for i in range(3): mn[i] = min(mn[i], q[i]); mx[i] = max(mx[i], q[i])
                h.update(json.dumps([el['from'], el['to']]).encode())
            for t in d.get('textures', []):
                s = t.get('source', '')
                if ',' not in s: texbad += 1; continue
                try:
                    im = Image.open(io.BytesIO(base64.b64decode(s.split(',', 1)[1]))).convert('RGBA')
                    if im.getextrema()[3][1] < 10: texbad += 1
                    else: texok += 1
                except Exception:
                    texbad += 1
        info.update(cubes=cubes, meshes=meshes, texok=texok, texbad=texbad, hash=h.hexdigest())
        if cubes == 0: probs.append('empty')
        if meshes > cubes: probs.append('mesh')
        if texbad: probs.append('badtex')
        if texok == 0: probs.append('notex')
        if cubes:
            size = [mx[i]-mn[i] for i in range(3)]
            info['size'] = [round(x, 1) for x in size]; info['min'] = [round(x, 1) for x in mn]
            if max(size) > 96: probs.append('huge')
            if max(size) < 1.5: probs.append('tiny')
    res.append({**e, 'probs': probs, **info})
json.dump(res, open(sys.argv[2], 'w'), ensure_ascii=False)
c = collections.Counter(p for r in res for p in r['probs'])
print(c)
print('bad entries', sum(1 for r in res if r['probs']))
# duplicates
dup = collections.defaultdict(list)
for r in res: dup[r.get('hash')].append(r['id'])
print('dup groups', sum(1 for v in dup.values() if len(v) > 1), 'extra', sum(len(v)-1 for v in dup.values() if len(v) > 1))
