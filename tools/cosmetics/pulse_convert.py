"""Pulse cosmetics (Bedrock geo + animations) -> Over Visuals zenith-format models in cos/p/."""
import json, os, sys, re, glob, base64, io, math
from PIL import Image
SRC, OUT = sys.argv[1], sys.argv[2]   # models dir, cos dir
os.makedirs(os.path.join(OUT, 'p'), exist_ok=True)
OFF = {1: ('BODY', -0.3), 2: ('HEAD', 0.5)}
def slug(n):
    n = re.sub(r'^(pulse|akvi4|bro9i|fluger|wota)_', '', n)
    return re.sub(r'[^a-z0-9]+', '_', n.lower()).strip('_'), n.replace('_', ' ').strip()

def box_faces(u, v, w, h, d, mirror):
    f = {'north': [u+d, v+d, u+d+w, v+d+h], 'east': [u, v+d, u+d, v+d+h], 'south': [u+2*d+w, v+d, u+2*d+2*w, v+d+h],
         'west': [u+d+w, v+d, u+2*d+w, v+d+h], 'up': [u+d+w, v+d, u+d, v], 'down': [u+d+2*w, v, u+d+w, v+d]}
    if mirror:
        f = {k: [x[2], x[1], x[0], x[3]] for k, x in f.items()}
        f['east'], f['west'] = f['west'], f['east']
    return f

def molang(expr, t):
    e = str(expr).lower().replace('q.', 'query.').replace('query.anim_time', 't').replace('query.life_time', 't')
    e = re.sub(r'query\.\w+', '0', e)
    e = e.replace('math.sin', 'msin').replace('math.cos', 'mcos').replace('math.abs', 'abs').replace('math.pi', str(math.pi))
    e = re.sub(r'math\.(\w+)', r'\1', e)
    try:
        return float(eval(e, {'__builtins__': {}}, {'t': t, 'msin': lambda a: math.sin(math.radians(a)), 'mcos': lambda a: math.cos(math.radians(a)),
                                                   'abs': abs, 'min': min, 'max': max, 'clamp': lambda a, b, c: max(b, min(c, a)), 'sqrt': math.sqrt,
                                                   'floor': math.floor, 'round': round, 'lerp': lambda a, b, c: a + (b - a) * c}))
    except Exception:
        return 0.0

def vec(v, t):
    if isinstance(v, dict): v = v.get('post', v.get('pre', [0, 0, 0]))
    if isinstance(v, (int, float, str)): v = [v, v, v]
    return [x if isinstance(x, (int, float)) else molang(x, t) for x in v][:3]

def channel(ch, length, conv):
    if ch is None: return None
    dyn = lambda v: any(isinstance(x, str) for x in (v if isinstance(v, list) else [v]))
    if isinstance(ch, dict) and all(re.match(r'^-?[\d.]+$', k) for k in ch):
        keys = sorted(((float(k), v) for k, v in ch.items()), key=lambda a: a[0])
        if any(dyn(v.get('post', v.get('pre')) if isinstance(v, dict) else v) for _, v in keys):
            return None
        return [[round(tk, 4)] + conv(vec(v, tk)) for tk, v in keys]
    if dyn(ch):  # molang - выборка
        n = max(2, int(length * 20))
        return [[round(i * length / n, 4)] + conv(vec(ch, i * length / n)) for i in range(n + 1)]
    return [[0.0] + conv(vec(ch, 0))]

def pick(anims, words, exclude=('gui', 'water', 'swim')):
    for w in words:
        for name in anims:
            low = name.lower()
            if any(x in low for x in exclude) and w not in ('sneak',): continue
            if low.split('.')[-1] == w or low.endswith(w) or (w in low and '.' not in low.replace('animation.', '', 1)):
                return name
    return None

index = []
for f in sorted(glob.glob(os.path.join(SRC, '*.json')), key=lambda s: int(re.findall(r'\d+', os.path.basename(s))[0])):
    d = json.load(open(f))
    sl, nice = slug(d['name'])
    sl = '%s_%s' % (sl, d['id'])
    png = Image.open(io.BytesIO(base64.b64decode(d['texture']))).convert('RGBA')
    out = {'texture': {}, 'bones': [], 'clips': {}}
    if d.get('type') == 'cape':
        ca = d.get('capeAnimation')
        if ca: size = [22, 17 * ca['frameCount']]
        else: size = [64, 32]
        out['texture']['size'] = size
        out['hides'] = ['cape']
        out['bones'].append({'name': 'mount', 'pivot': [0, 0, 0], 'rotation': [0, 0, 0], 'anchor': 'BODY', 'cubes': []})
        seg = 16 / 3
        for k in range(3):
            v1, v2 = 1 + seg * k, 1 + seg * (k + 1)
            faces = {'south': [1, v1, 11, v2], 'north': [12, v1, 22, v2], 'east': [0, v1, 1, v2], 'west': [11, v1, 12, v2]}
            if k == 0: faces['up'] = [1, 0, 11, 1]
            if k == 2: faces['down'] = [11, 0, 21, 1]
            out['bones'].append({'name': 'cape%d' % k, 'pivot': [0, 0, 2.5] if k == 0 else [0, seg, 0], 'rotation': [0, 0, 0],
                                 'parent': 'mount' if k == 0 else 'cape%d' % (k - 1),
                                 'driver': {'type': 'cloth', 'args': [[0.5, 3.5, 0.7, 0.0], [0.28, 6.1, 0.82, 0.35], [0.28, 8.7, 0.94, 0.7]][k]},
                                 'cubes': [{'from': [-5, 0, 0], 'size': [10, seg, 1], 'faces': faces}]})
        slot, grp = 'CAPE', 'capes'
    else:
        geo = d['model']['minecraft:geometry'][0]
        desc = geo['description']
        out['texture']['size'] = [desc.get('texture_width', 64), desc.get('texture_height', 64)]
        anchor, off = OFF.get(d.get('pos', 1), ('BODY', -0.3))
        s = float(d.get('scale', 1) or 1)
        X, Y, Z = float(d.get('x', 0)), float(d.get('y', 0)), float(d.get('z', 0))
        J = lambda p: [s * p[0], -s * p[1], s * p[2]]
        pivots = {b['name']: J(b.get('pivot', [0, 0, 0])) for b in geo['bones']}
        out['bones'].append({'name': '_mount', 'pivot': [-16 * X, -16 * (Y + off), 16 * Z], 'rotation': [0, 0, 0], 'anchor': anchor, 'cubes': []})
        for b in geo['bones']:
            P = pivots[b['name']]
            par = b.get('parent') if b.get('parent') in pivots else None
            base = pivots[par] if par else [0, 0, 0]
            cubes = []
            for c in b.get('cubes', []):
                o, sz = c.get('origin', [0, 0, 0]), c.get('size', [0, 0, 0])
                inf = c.get('inflate', 0)
                fr = [s * o[0] - P[0], -s * (o[1] + sz[1]) - P[1], s * o[2] - P[2]]
                cc = {'from': [round(x, 4) for x in fr], 'size': [round(s * x, 4) for x in sz]}
                if inf: cc['inflate'] = s * inf
                uv = c.get('uv', [0, 0])
                if isinstance(uv, dict):
                    cc['faces'] = {k: [v['uv'][0], v['uv'][1], v['uv'][0] + v['uv_size'][0], v['uv'][1] + v['uv_size'][1]]
                                   for k, v in uv.items() if 'uv' in v and 'uv_size' in v}
                else:
                    cc['faces'] = box_faces(uv[0], uv[1], math.floor(sz[0]), math.floor(sz[1]), math.floor(sz[2]), c.get('mirror', b.get('mirror', False)))
                if c.get('rotation'):
                    cp = J(c.get('pivot', o))
                    cc['origin'] = [cp[i] - P[i] for i in range(3)]
                    cc['rotation'] = c['rotation']
                cubes.append(cc)
            out['bones'].append({'name': b['name'], 'pivot': [round(P[i] - base[i], 4) for i in range(3)], 'rotation': b.get('rotation', [0, 0, 0]),
                                 'parent': par or '_mount', 'cubes': cubes})
        anims = (d.get('animation') or {}).get('animations', {})
        want = {'idle': ['idle', 'main', 'animation', 'anim', 'loop'], 'walk': ['walk', 'moving', 'move', 'run'], 'glide': ['elytra', 'flying'], 'sneak': ['sneak']}
        names = list(anims.keys())
        if len(names) == 1 and 'gui' not in names[0].lower(): want['idle'] = [names[0].lower().split('.')[-1]]
        for clip, words in want.items():
            n = pick(anims, words)
            if not n: continue
            a = anims[n]
            length = float(a.get('animation_length', 0) or 0)
            bones = {}
            for bn, ch in (a.get('bones') or {}).items():
                L = length or 2.0
                r = channel(ch.get('rotation'), L, lambda v: [v[0], v[1], v[2]])
                p = channel(ch.get('position'), L, lambda v: [s * v[0], -s * v[1], s * v[2]])
                sc = channel(ch.get('scale'), L, lambda v: v)
                e = {}
                if r: e['rotation'] = r
                if p: e['position'] = p
                if sc: e['scale'] = sc
                if e: bones[bn] = e
                if not length:
                    for k in e.values(): length = max(length, k[-1][0])
            if bones:
                loop = a.get('loop', True)
                out['clips'][clip] = {'length': length or 1.0, 'loop': loop is not False, 'bones': bones}
        if 'idle' not in out['clips']:
            rest = [n for n in names if not any(x in n.lower() for x in ('gui', 'water', 'swim', 'sneak'))]
            if 'walk' in out['clips']: out['clips']['idle'] = out['clips']['walk']
            elif rest:
                a = anims[rest[0]]; L = float(a.get('animation_length', 0) or 2.0); bones = {}
                for bn, ch in (a.get('bones') or {}).items():
                    e = {}
                    r = channel(ch.get('rotation'), L, lambda v: [v[0], v[1], v[2]]); p = channel(ch.get('position'), L, lambda v: [s * v[0], -s * v[1], s * v[2]])
                    sc = channel(ch.get('scale'), L, lambda v: v)
                    if r: e['rotation'] = r
                    if p: e['position'] = p
                    if sc: e['scale'] = sc
                    if e: bones[bn] = e
                if bones: out['clips']['idle'] = {'length': L, 'loop': True, 'bones': bones}
        cat = d.get('category')
        low = d['name'].lower()
        grp = 'pets' if cat == 2 else 'wings' if 'wing' in low else 'hats' if d.get('pos') == 2 else 'back'
        slot = 'PULSE'
        if grp in ('wings', 'back'): out['hides'] = ['cape']
    name = 'p/%s' % sl
    json.dump(out, open(os.path.join(OUT, name + '.json'), 'w'), separators=(',', ':'))
    png.save(os.path.join(OUT, name + '.png'))
    index.append({'id': name, 'n': nice, 'src': 'pulse', 'grp': grp, 'slot': 'PULSE', 'f': [name + '.json'], 'clips': sorted(out['clips'])})
json.dump(index, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'pulse_index.json'), 'w'), ensure_ascii=False, indent=0)
for e in index: print(e['id'], e['grp'], e['clips'])
