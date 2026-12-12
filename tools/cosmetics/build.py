"""
Собирает косметику из распакованного cosmetic.zip в ресурсы мода.

  python3 build.py <папка cosmetic.zip> <src/main/resources/assets/overvisuals/cos>

zenith/    - готовый формат (кости, анимации, частицы, питомцы) -> cos/z/<категория>/<имя>.json + .png
community/ - .bbmodel (шапки, рюкзаки, крылья, оружие, плюшевые питомцы, персонажи) -> cos/c/<имя>.bbmodel
figura/    - аватары Figura (.bbmodel с текстурами внутри) -> cos/f/<аватар>/<n>.bbmodel; скрипты .lua не нужны
Слот (голова, спина, оружие, питомец, персонаж...) определяется по названию набора и по размерам модели.
Итог - cos/index.json со списком всего, что есть.
"""
import json, os, re, sys, shutil

SRC, OUT = sys.argv[1], sys.argv[2]

WEAPON = ('mjweapons', 'fantasyweapons', 'refinedtools', 'dtwweapons', 'simplyswords', 'hardwarereforged',
          'spellsarsenal', 'minecells', 'sololeveling')
HEAD = ('vesture', 'vestureextra', 'simplehats', 'hatsplus', 'cobblehats', 'createcrowns')
BACK = ('vanillabackpacks', 'backpacks', 'sophisticatedpacks', 'lucariopack', 'campinggear')
WINGS = ('ep', 'gte')
PLUSH = ('plushiescollection', 'mikuplushies', 'plushiemod', 'plushiebuddies', 'plushables', 'perfectplushies',
         'justblahaj', 'blahajtotem', 'totempets', 'fnaf', 'kawaii', 'cakes', 'doll3d', 'pokopia')
CHAR = ('tlm', 'tlmbp', 'bb', 'umu')
DROP_WORDS = ('item', 'block', 'custom', 'on', 'head', 'figura', 'avatar', 'gh', 'touhou', 'little', 'maid')


def pretty(name, prefix=''):
    n = re.sub(r'\.(bbmodel|json)$', '', name)
    if prefix and n.startswith(prefix + '_'):
        n = n[len(prefix) + 1:]
    words = [w for w in re.split(r'[_\-\s]+', n) if w and w.lower() not in DROP_WORDS]
    s = ' '.join(words) or n
    return s[:1].upper() + s[1:]


def bbox_bb(d):
    mn, mx = [1e9] * 3, [-1e9] * 3
    for e in d.get('elements', []):
        pts = []
        if 'from' in e and 'to' in e:
            pts = [e['from'], e['to']]
        elif e.get('type') == 'mesh':
            o = e.get('origin', [0, 0, 0])
            pts = [[o[i] + v[i] for i in range(3)] for v in e.get('vertices', {}).values()]
        for p in pts:
            for i in range(3):
                mn[i] = min(mn[i], p[i]); mx[i] = max(mx[i], p[i])
    return mn, mx


def group_names(d):
    out = []
    def walk(o):
        for x in o:
            if isinstance(x, dict):
                out.append(x.get('name', '').lower()); walk(x.get('children', []))
    walk(d.get('outliner', []))
    return out


def is_character(names):
    j = ' '.join(names)
    arms = ('arm' in j) or ('hand' in j)
    legs = 'leg' in j
    return 'head' in j and ('body' in j or 'torso' in j) and arms and legs


def slot_by_shape(mn, mx, names):
    if mn[0] > 1e8:
        return None
    h = mx[1] - mn[1]
    if is_character(names) and h > 18:
        return 'CHARACTER'
    if mn[1] >= 22:
        return 'HEAD'
    if mn[2] >= 1.5 and mx[1] <= 30 and mn[1] >= 3:
        return 'BACK'
    if mn[1] < 2 and h <= 16 and (mx[0] - mn[0]) > 3:
        return 'PET'
    if h >= 10 and (mx[0] - mn[0]) <= 7 and (mx[2] - mn[2]) <= 7:
        return 'WEAPON'
    if 8 <= mn[1] and mx[1] <= 26:
        return 'BODY'
    return 'PET'


def minify_bb(d):
    # анимации Figura-скриптов и лишнее оставляем как есть; убираем только тяжёлые ненужные поля
    for k in ('history', 'reference_images', 'display', 'animation_controllers', 'timeline_setups', 'export_options'):
        d.pop(k, None)
    return d


index = []
if os.path.exists(OUT):
    shutil.rmtree(OUT)

# ---------- zenith ----------
ZCAT = {'capes': 'CAPE', 'characters': 'CHARACTER', 'politicians': 'CHARACTER', 'necklaces': 'NECK',
        'watches': 'WRIST', 'pets': 'PET', 'weapons': 'WEAPON', 'items': 'WEAPON'}
zsrc = os.path.join(SRC, 'zenith')
for cat in sorted(os.listdir(os.path.join(zsrc, 'models'))):
    for f in sorted(os.listdir(os.path.join(zsrc, 'models', cat))):
        if not f.endswith('.json'):
            continue
        name = f[:-5]
        d = json.load(open(os.path.join(zsrc, 'models', cat, f)))
        slot = ZCAT.get(cat)
        if cat == 'clothing':
            anchors = {b.get('anchor') for b in d['bones'] if b.get('parent') is None}
            slot = 'HEAD' if anchors == {'HEAD'} else 'BODY'
        if 'pull' in d.get('clips', {}):
            slot = 'BOW'
        os.makedirs(os.path.join(OUT, 'z', cat), exist_ok=True)
        json.dump(d, open(os.path.join(OUT, 'z', cat, f), 'w'), separators=(',', ':'))
        png = os.path.join(zsrc, 'textures', cat, name + '.png')
        if os.path.exists(png):
            shutil.copy(png, os.path.join(OUT, 'z', cat, name + '.png'))
        index.append({'id': 'z/' + cat + '/' + name, 'n': pretty(name), 'src': 'zenith', 'grp': cat, 'slot': slot,
                      'f': ['z/' + cat + '/' + f]})

# ---------- community ----------
csrc = os.path.join(SRC, 'community', 'models')
os.makedirs(os.path.join(OUT, 'c'), exist_ok=True)
for f in sorted(os.listdir(csrc)):
    if not f.endswith('.bbmodel'):
        continue
    try:
        d = json.load(open(os.path.join(csrc, f)))
    except Exception as e:
        print('skip', f, e); continue
    prefix = f.split('_')[0]
    names = group_names(d)
    mn, mx = bbox_bb(d)
    if prefix in WEAPON:
        slot = 'WEAPON'
    elif prefix in HEAD:
        slot = 'HEAD'
    elif prefix in BACK or prefix in WINGS:
        slot = 'BACK'
    elif prefix in PLUSH:
        slot = 'PET'
    elif prefix in CHAR:
        slot = 'CHARACTER' if is_character(names) else slot_by_shape(mn, mx, names)
    else:
        slot = slot_by_shape(mn, mx, names)
    if slot is None:
        continue
    if slot == 'WEAPON' and ('pulling' in f or '_bow' in f and 'pulling' in f):
        continue  # кадры натяжения лука - отдельные модели, достаточно основной
    json.dump(minify_bb(d), open(os.path.join(OUT, 'c', f), 'w'), separators=(',', ':'))
    index.append({'id': 'c/' + f[:-8], 'n': pretty(f, prefix), 'src': 'community', 'grp': prefix, 'slot': slot,
                  'f': ['c/' + f]})

# ---------- figura ----------
fsrc = os.path.join(SRC, 'figura')
for av in sorted(os.listdir(fsrc)):
    path = os.path.join(fsrc, av)
    if not os.path.isdir(path):
        continue
    models = []
    for root, _, files in os.walk(path):
        for f in sorted(files):
            if f.endswith('.bbmodel'):
                models.append(os.path.join(root, f))
    if not models:
        continue
    safe = re.sub(r'[^a-z0-9_]+', '_', av.lower()).strip('_')
    os.makedirs(os.path.join(OUT, 'f', safe), exist_ok=True)
    files, names, mn, mx = [], [], [1e9] * 3, [-1e9] * 3
    for i, m in enumerate(models):
        d = json.load(open(m))
        a, b = bbox_bb(d)
        mn = [min(mn[k], a[k]) for k in range(3)]; mx = [max(mx[k], b[k]) for k in range(3)]
        names += group_names(d)
        json.dump(minify_bb(d), open(os.path.join(OUT, 'f', safe, '%d.bbmodel' % i), 'w'), separators=(',', ':'))
        files.append('f/%s/%d.bbmodel' % (safe, i))
    slot = 'CHARACTER' if is_character(names) else slot_by_shape(mn, mx, names)
    low = av.lower()
    if 'wing' in low:
        slot = 'BACK'
    elif 'pet' in low or 'axolotl' in low or 'rabbit' in low or 'bunny' in low:
        slot = 'PET' if slot != 'CHARACTER' else slot
    elif 'axe' in low or 'scythe' in low:
        slot = 'WEAPON'
    elif 'coat' in low:
        slot = 'BODY' if slot != 'CHARACTER' else slot
    index.append({'id': 'f/' + safe, 'n': re.sub(r'^\d+[a-z]?_', '', av).replace('_', ' ').replace('-', ' '),
                  'src': 'figura', 'grp': 'figura', 'slot': slot, 'f': files})

json.dump(index, open(os.path.join(OUT, 'index.json'), 'w'), ensure_ascii=False, separators=(',', ':'))
from collections import Counter
print(len(index), Counter(i['slot'] for i in index))
print(Counter((i['src'], i['slot']) for i in index))
