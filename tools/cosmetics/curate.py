import json, os, re, sys, collections, hashlib
COS = sys.argv[1]
A = {x['id']: x for x in json.load(open(sys.argv[2]))}
idx = json.load(open(os.path.join(COS, 'index.json')))
ids = {e['id'] for e in idx}
drop, move = {}, {}

def D(e, why): drop[e['id']] = why
STATE = r'_(sitting|sitti|lying_down|flying|attacking_flying|large|opened|blocking|brushing_\d+|pulling_\d+|using|throwing|cast|left|arrow|firework|firework_multishot|multishot|charged|sleeping|standing|\d)$'
for e in idx:
    i, a = e['id'], A[e['id']]
    name = i.lower()
    if a['probs']: D(e, 'сломана: ' + ','.join(a['probs'])); continue
    if e['src'] == 'zenith':
        if e['grp'] == 'clothing' and e['slot'] == 'BODY':
            m = json.load(open(os.path.join(COS, e['f'][0])))
            if {b.get('anchor') for b in m['bones'] if b.get('parent') is None} == {'BODY'}:
                move[i] = 'BACK'  # крылья, рюкзаки, колчаны - на спину
        continue
    # кадры анимации и позы, если есть основная модель
    m = re.search(STATE, i)
    if m:
        base = i[:m.start()]
        alts = [base, base + '_closed', base + '_plush', base + '_0']
        if any(b in ids and b != i for b in alts) or m.group(1) in ('opened', 'blocking', 'using', 'throwing', 'cast', 'left', 'arrow', 'firework', 'firework_multishot', 'multishot', 'charged') or re.match(r'(brushing|pulling)_', m.group(1)):
            D(e, 'кадр/поза: ' + m.group(1)); continue
    g = e['grp']
    if re.search(r'held_bow_[12]_', name): D(e, 'кадр/поза: натяжение'); continue
    if g == 'accessories' and not re.search(r'tiara|glasses', name): D(e, 'не для головы'); continue
    if g == 'bountifulbaubles': D(e, 'щит на голове'); continue
    if g == 'cosmeticspack': D(e, 'меч на голове'); continue
    if g == 'biocraft' and not re.search(r'_hat$', name): D(e, 'не аксессуар'); continue
    if g == 'trinketsbaubles' and re.search(r'moon_rose|cowbell|block_ender_tiara', name): D(e, 'лишнее/дубль'); continue
    if g in ('tlmbp',) or (g == 'tlm' and e['slot'] == 'PET'): D(e, 'часть модели горничной'); continue
    if g == 'bb':
        WEAP = r'axe|sword|blade|katana|lance|dagger|claw|nunchaku|_sai$|macuahuitl|warhammer|bayonet|fightstick|_sa$|zeke'
        if re.search(WEAP, name) and 'shield' not in name and a['min'][0] >= 0:
            move[i] = 'WEAPON'; continue
        if e['slot'] == 'CHARACTER' and 26 <= a['size'][1] <= 45 and a['size'][0] <= 30 \
                and not re.search(r'example|_src$|player_model|emotes|gender|playerlocator|butterflywings_gh', name):
            continue
        if re.search(r'catplushie|avatar_plushie|figuracreations_crab|fox_mask|fox_hood', name): continue
        D(e, 'часть чужого аватара / не носится'); continue
    if g == 'figura':
        if re.search(r'bunny_asset|flower_hat|wynn_extra_bends|hornet_full_pack', name): D(e, 'часть аватара / огромная'); continue
    # оружие: луки и арбалеты - во вкладку «Луки»
    if e['slot'] == 'WEAPON':
        n = name.replace('_', ' ')
        if re.search(r'crossbow|\bbow\b|bow3d|\bbows\b', n) and not re.search(r'elbow|rainbow|bowl', n):
            move[i] = 'BOW'
        if a.get('min') and (a['min'][0] < -12 or a['min'][0] + a['size'][0] > 30 or max(a['size']) > 64):
            D(e, 'не в руке (смещена)'); move.pop(i, None)
# точные дубли (та же форма и та же текстура)
seen = {}
for e in idx:
    if e['id'] in drop: continue
    h = hashlib.md5()
    for f in e['f']:
        h.update(open(os.path.join(COS, f), 'rb').read())
        png = os.path.join(COS, f[:-5] + '.png')
        if f.endswith('.json') and os.path.exists(png): h.update(open(png, 'rb').read())
    k = h.hexdigest()
    if k in seen: D(e, 'дубль ' + seen[k])
    else: seen[k] = e['id']
new = []
for e in idx:
    if e['id'] in drop: continue
    if e['id'] in move: e = {**e, 'slot': move[e['id']]}
    new.append(e)
print('было', len(idx), 'стало', len(new), 'удалено', len(drop), 'перенесено', len(move))
print(collections.Counter(w.split(':')[0].split(' ')[0] for w in drop.values()))
print('слоты', collections.Counter(e['slot'] for e in new))
json.dump({'drop': drop, 'move': move}, open('curate_log.json', 'w'), ensure_ascii=False, indent=1)
if len(sys.argv) > 3:
    json.dump(new, open(os.path.join(COS, 'index.json'), 'w'), ensure_ascii=False, separators=(',', ':'))
    keep = {f for e in new for f in e['f']}
    keep |= {f[:-5] + '.png' for f in keep if f.endswith('.json')}
    n = 0
    for e in idx:
        if e['id'] in drop:
            for f in e['f']:
                for p in (f, f[:-5] + '.png' if f.endswith('.json') else None):
                    if p and p not in keep and os.path.exists(os.path.join(COS, p)):
                        os.remove(os.path.join(COS, p)); n += 1
    print('файлов удалено', n)
