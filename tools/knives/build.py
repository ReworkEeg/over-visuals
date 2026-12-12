"""Конвертер ножей (Bedrock geo + анимации TaCZ) в формат моделей Over Visuals (как Zenith).
python3 build.py <распакованный cs.zip> <resources/assets/overvisuals>"""
import json, os, shutil, sys

SRC, OUT = sys.argv[1], sys.argv[2]
KN = os.path.join(OUT, 'knives')
SND = os.path.join(OUT, 'sounds', 'knife')
os.makedirs(KN, exist_ok=True)
os.makedirs(SND, exist_ok=True)
KEEP_ROOTS = {'root'}
LOCATORS = {'camera', 'idle_view', 'thirdperson_hand', 'righthand_pos', 'lefthand_pos', 'righthand', 'lefthand'}


def flip(p):
    return [-p[0], -p[1], p[2]]


def num(v):
    try:
        return float(v)
    except Exception:
        return 0.0


def vec(v):
    if isinstance(v, (int, float, str)):
        return [num(v)] * 3
    return [num(x) for x in v[:3]]


def rot(v):
    # повороты Bedrock -> оси Java-модели: X и Y меняют знак
    x = vec(v)
    return [-x[0], -x[1], x[2]]


def convert_geo(path):
    g = json.load(open(path))['minecraft:geometry'][0]
    d = g['description']
    bones = {b['name']: b for b in g['bones']}
    out_bones, loc = [], {}

    def root_of(b):
        while 'parent' in b and b['parent'] in bones:
            b = bones[b['parent']]
        return b['name']

    for b in g['bones']:
        name = b['name']
        r = root_of(b)
        pv = b.get('pivot', [0, 0, 0])
        if name in LOCATORS:
            loc[name] = flip(pv)
        if r not in KEEP_ROOTS:
            continue
        par = bones.get(b.get('parent')) if b.get('parent') else None
        ppv = par.get('pivot', [0, 0, 0]) if par else [0, 0, 0]
        jp = flip(pv)
        jpp = flip(ppv) if par else [0, 0, 0]
        nb = {'name': name, 'pivot': [jp[i] - jpp[i] for i in range(3)], 'rotation': rot(b.get('rotation', [0, 0, 0])), 'cubes': []}
        if par:
            nb['parent'] = par['name']
        for c in b.get('cubes', []):
            o, s = c['origin'], c['size']
            fr = [-(o[0] + s[0]) - jp[0], -(o[1] + s[1]) - jp[1], o[2] - jp[2]]
            cube = {'from': fr, 'size': s, 'faces': {}}
            if c.get('inflate'):
                cube['inflate'] = c['inflate']
            if 'rotation' in c:
                cp = flip(c.get('pivot', [0, 0, 0]))
                cube['origin'] = [cp[i] - jp[i] for i in range(3)]
                cube['rotation'] = rot(c['rotation'])
            uv = c.get('uv')
            if isinstance(uv, dict):
                for f, fv in uv.items():
                    u, v = fv['uv']
                    w, h = fv.get('uv_size', [0, 0])
                    cube['faces'][f] = [u, v, u + w, v + h]
            elif isinstance(uv, list):  # развёртка коробкой
                u, v = uv
                sx, sy, sz = s
                cube['faces'] = {'east': [u, v + sz, u + sz, v + sz + sy], 'north': [u + sz, v + sz, u + sz + sx, v + sz + sy],
                                 'west': [u + sz + sx, v + sz, u + 2 * sz + sx, v + sz + sy],
                                 'south': [u + 2 * sz + sx, v + sz, u + 2 * sz + 2 * sx, v + sz + sy],
                                 'up': [u + sz + sx, v + sz, u + sz, v], 'down': [u + sz + 2 * sx, v, u + sz + sx, v + sz]}
            nb['cubes'].append(cube)
        out_bones.append(nb)
    return {'texture': {'size': [d['texture_width'], d['texture_height']]}, 'bones': out_bones, 'locators': loc}


def keys(ch, pos, rotc=False):
    if isinstance(ch, (list, int, float, str)):
        ch = {'0.0': ch}
    out, cat = [], False
    for t, v in ch.items():
        if isinstance(v, dict):
            if v.get('lerp_mode') == 'catmullrom':
                cat = True
            v = v.get('post', v.get('pre', [0, 0, 0]))
            if isinstance(v, dict):
                v = v.get('vector', [0, 0, 0])
        x = vec(v)
        if pos:
            x = [x[0], -x[1], x[2]]
        elif rotc:
            x = [-x[0], -x[1], x[2]]
        out.append([num(t)] + x)
    out.sort(key=lambda k: k[0])
    return out, cat


def convert_anim(path):
    clips, sounds = {}, {}
    for name, a in json.load(open(path))['animations'].items():
        c = {'length': a.get('animation_length', 0) or 0, 'loop': name in ('static_idle', 'idle'), 'bones': {}}
        for bn, ch in a.get('bones', {}).items():
            o, lin = {}, True
            for k in ('rotation', 'position', 'scale'):
                if k in ch:
                    o[k], cat = keys(ch[k], k == 'position', k == 'rotation')
                    if cat:
                        lin = False
            o['linear'] = lin
            c['bones'][bn] = o
        if c['length'] == 0:
            c['length'] = max([k[0] for b in c['bones'].values() for ch in ('rotation', 'position', 'scale') for k in b.get(ch, [])] or [0])
        se = []
        for t, v in a.get('sound_effects', {}).items():
            for e in (v if isinstance(v, list) else [v]):
                eff = e.get('effect', '')
                if eff:
                    se.append([num(t), eff.split('/')[-1]])
                    sounds[eff.split('/')[-1]] = 1
        if se:
            c['sounds'] = sorted(se)
        clips[name] = c
    return clips, sounds


index, all_sounds = [], {}
geos, anims = {}, {}
for f in sorted(os.listdir(os.path.join(SRC, 'display', 'melee'))):
    d = json.load(open(os.path.join(SRC, 'display', 'melee', f)))
    skin = f[:-5]
    model = d['model'].split('/')[-1]
    anim = d['animation'].split('/')[-1]
    tex = d['texture'].split('/')[-1]
    if model not in geos:
        geos[model] = convert_geo(os.path.join(SRC, 'geo_models', 'melee', model + '.json'))
        clips, snd = convert_anim(os.path.join(SRC, 'animations', 'melee', anim + '.animation.json'))
        all_sounds.update(snd)
        out = dict(geos[model])
        out['clips'] = clips
        json.dump(out, open(os.path.join(KN, model + '.json'), 'w'), separators=(',', ':'))
    shutil.copy(os.path.join(SRC, 'textures', 'melee', tex + '.png'), os.path.join(KN, skin + '.png'))
    slot = os.path.join(SRC, 'textures', 'melee', 'slot', skin + '.png')
    if os.path.exists(slot):
        shutil.copy(slot, os.path.join(KN, skin + '_icon.png'))
    index.append({'id': skin, 'model': model, 'tex': skin})
json.dump(index, open(os.path.join(KN, 'index.json'), 'w'), indent=1)

# звуки
sj_path = os.path.join(OUT, 'sounds.json')
sj = json.load(open(sj_path)) if os.path.exists(sj_path) else {}
sdir = os.path.join(SRC, 'tacz_sounds', 'melee', 'knife')
for f in os.listdir(sdir):
    if f.endswith('.ogg'):
        shutil.copy(os.path.join(sdir, f), os.path.join(SND, f))
        sj['knife.' + f[:-4]] = {'sounds': ['overvisuals:knife/' + f[:-4]]}
json.dump(sj, open(sj_path, 'w'), indent=1)
print(len(index), 'skins', len(geos), 'models', 'sounds used', sorted(all_sounds))
