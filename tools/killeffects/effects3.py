"""Третья волна: переделаны оставшиеся эффекты (огонь, взрыв, щупальца, растение, KO, звук, цифра, песок,
пепел, природа, мороз, кислота, чернила, магниты, оригами, тетрис, аркада, плавление)."""
import math
from effects2 import EFFECTS, fx, GLOW, GLASS, halo
from bblib import burst, rise, ring, shockwave, humanoid, text, blob

VICTIM = dict(legs="#2E3A55")


def victim(m, name="body", face="face"):
    return humanoid(m.root, "#4F6E96", "#C9A88A", name=name, face=face, **VICTIM)


def puff(m, n, c, r0, cols, t0, life, height=8, size=(3, 6), name="puff", spread=6):
    """Клубы дыма: растут, поднимаются и тают (полупрозрачные скруглённые)."""
    r = m.rng
    for i in range(n):
        a = r.uniform(0, math.tau)
        p = [c[0] + math.cos(a) * r.uniform(0, r0), c[1] + r.uniform(-2, 2), c[2] + math.sin(a) * r.uniform(0, r0)]
        s = r.uniform(*size)
        b = m.bone(f"{name}{i}", p)
        blob(b, p, s, r.choice(cols))
        st = t0 + r.uniform(0, 0.4)
        L = r.uniform(*life)
        b.scl(0, 0, "step").scl(st, 0.2).scl(st + L * 0.3, 1.1, "catmullrom").scl(st + L, 0, "catmullrom")
        b.pos(st, (0, 0, 0)).pos(st + L, (math.cos(a) * spread, height + r.uniform(0, 6), math.sin(a) * spread), "catmullrom")
        b.rot(st, (0, 0, 0)).rot(st + L, (0, r.uniform(-90, 90), 0))


# ---------------------------------------------------------------- огонь
@fx("hellfire_burn", 3.0)
def hellfire_burn(m):
    r = m.rng
    scorch = m.bone("scorch", [0, 0, 0])
    for i in range(14):
        a = math.tau * i / 14
        scorch.box([math.cos(a) * 8, 0.2, math.sin(a) * 8], [5, 0.4, 5], ("ash", "#2A0A00"), rot=[0, -math.degrees(a), 0])
    scorch.box([0, 0.25, 0], [14, 0.4, 14], ("ash", "#1A0500"))
    for i in range(8):  # трещины лавы на земле
        a = math.tau * i / 8 + 0.2
        scorch.box([math.cos(a) * 7, 0.45, math.sin(a) * 7], [6, 0.2, 0.7], GLOW("#FF6A00", 0.95), rot=[0, -math.degrees(a), 0])
    scorch.appear(0, 0.3).scl(2.7, 1).scl(3.0, 0)
    # языки пламени: плотное ядро + полупрозрачная оболочка, трепещут
    for i in range(22):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 8)
        c = [math.cos(a) * rr, 0, math.sin(a) * rr]
        h = r.uniform(8, 24) * (1 - rr / 12)
        w = r.uniform(1.8, 3.2)
        b = m.bone(f"fl{i}", c)
        b.box([c[0], h / 2, c[2]], [w, h, w], ("fire", "#FF7A00"))
        b.box([c[0], h * 0.55, c[2]], [w * 1.7, h * 1.1, w * 1.7], ("glow", "#FF8A00", 0.28))
        b.scl(0, (1, 0, 1)).scl(r.uniform(0.05, 0.35), (1, 0, 1))
        t = r.uniform(0.2, 0.45)
        for k in range(9):
            b.scl(t + k * 0.27, (1 + r.uniform(-0.1, 0.1), r.uniform(0.65, 1.25), 1), "catmullrom")
            b.rot(t + k * 0.27, (r.uniform(-6, 6), 0, r.uniform(-6, 6)), "catmullrom")
        b.scl(2.6, 1).scl(3.0, (1, 0, 1))
    body = humanoid(m.root, ("ash", "#2B1A14"), ("ash", "#3A241A"), face="facehollow", legs=("ash", "#22140F"))
    body.scl(0.3, 1).scl(1.4, (0.95, 0.95, 0.95)).scl(1.9, (0.9, 0.5, 0.9)).scl(2.2, 0)
    body.rot(1.2, (0, 0, 0)).rot(1.9, (12, 0, 0))
    rise(m, 30, 8, [GLOW("#FFC400", 0.95), GLOW("#FF7A00", 0.95), ("plain", "#FFE680")], height=(22, 44), size=(0.4, 0.9),
         t0=0.2, life=(0.8, 1.4), name="em")
    puff(m, 10, [0, 26, 0], 5, [("glow", "#3B3B3B", 0.5), ("glow", "#555555", 0.45)], 0.5, (1.2, 1.8), height=16, name="smoke")


@fx("colorful_explosion", 2.4)
def colorful_explosion(m):
    cols = ["#FF3B3B", "#FF9F1C", "#FFE14D", "#3BE87A", "#3BB8FF", "#9B5BFF", "#FF5BC8"]
    fire = m.bone("fireball", [0, 16, 0])
    blob(fire, [0, 16, 0], 8, ("glow", "#FFFFFF", 0.95))
    blob(fire, [0, 16, 0], 13, ("glow", "#FFC94D", 0.55))
    blob(fire, [0, 16, 0], 18, ("glow", "#FF6A3B", 0.25))
    fire.scl(0, 0).scl(0.1, 1.2, "catmullrom").scl(0.25, 1.0).scl(0.45, 0)
    shockwave(m, [0, 1, 0], GLOW("#FFE14D", 0.85), 0.05, 0.6, 32)
    shockwave(m, [0, 16, 0], GLOW("#FFFFFF", 0.7), 0.05, 0.4, 26, name="air")
    burst(m, 44, [0, 16, 0], [("plain", c) for c in cols], speed=(14, 32), up=(8, 26), size=(1.2, 2.6), t0=0.08,
          life=(1.0, 1.6), name="c")
    burst(m, 34, [0, 16, 0], [("paper", c) for c in cols], speed=(6, 14), up=(14, 28), size=(1.2, 1.8), t0=0.15,
          life=(1.6, 2.2), gravity=12, spin=900, flat=True, name="confetti")
    puff(m, 10, [0, 16, 0], 6, [("glow", "#8A8A8A", 0.4), ("glow", "#B0B0B0", 0.35)], 0.2, (1.0, 1.6), height=10, name="smoke")
    rise(m, 16, 6, [GLOW("#FFE14D", 0.95), GLOW("#FFFFFF", 0.95)], height=(10, 24), size=(0.4, 0.8), t0=0.1, life=(0.6, 1.0),
         y0=(12, 20), name="spark")


# ---------------------------------------------------------------- щупальца и растение
@fx("tentacle_grasp", 3.2)
def tentacle_grasp(m):
    skin = [("skin", c) for c in ("#5B2A86", "#7B3FB0", "#4A2270")]
    hole = m.bone("hole", [0, 0, 0])
    for k, rad in enumerate((5, 8, 11)):
        for i in range(10 + k * 6):
            a = math.tau * i / (10 + k * 6)
            hole.box([math.cos(a) * rad, 0.2 + k * 0.05, math.sin(a) * rad], [4.2, 0.4, 3.4],
                     [("liquid", "#0B0410"), ("liquid", "#1A0A2A"), GLOW("#6A2CB0", 0.6)][k], rot=[0, -math.degrees(a), 0])
    hole.appear(0, 0.3).scl(2.9, 1).scl(3.2, 0)
    hole.rot(0, (0, 0, 0)).rot(3.2, (0, -200, 0))
    for k in range(6):
        a = math.tau * k / 6
        base = [math.cos(a) * 8.5, 0, math.sin(a) * 8.5]
        root = m.bone(f"t{k}", base)
        root.rot(0, (0, 180 - math.degrees(a), 0))
        seg = root
        for j in range(8):
            y = j * 4
            s = seg.bone(f"t{k}_{j}", [base[0], y, base[2]])
            w = 3.6 - j * 0.38
            s.box([base[0], y + 2, base[2]], [w, 4.3, w], skin[j % 3])
            # присоски с внутренней стороны
            if j < 7:
                s.box([base[0] + w * 0.52, y + 2, base[2]], [0.5, 1.3, 1.3], ("plain", "#E7B7FF"))
            wob = (k * 0.7 + j * 0.4)
            s.rot(0, (0, 0, 0))
            for n, t in enumerate((0.5, 0.9, 1.3, 1.7, 2.1, 2.5)):
                bend = -(2 + j * 1.3) * min(1, t / 1.2) * 1.6 + math.sin(t * 5 + wob) * 3
                s.rot(t, (math.cos(t * 4 + wob) * 3, 0, bend), "catmullrom")
            s.rot(2.8, (0, 0, 6), "catmullrom")
            seg = s
        root.scl(0, (1, 0, 1)).scl(0.15 + k * 0.05, (1, 0, 1)).scl(0.8 + k * 0.05, (1, 1.05, 1), "catmullrom") \
            .scl(1.0, 1).scl(2.4, 1).scl(3.0, (1, 0, 1), "catmullrom")
    body = victim(m)
    body.rot(1.0, (0, 0, 0)).rot(1.3, (0, 0, 4)).rot(1.5, (0, 0, -4)).rot(1.7, (0, 0, 0))
    body.pos(1.5, (0, 0, 0)).pos(2.6, (0, -34, 0), "catmullrom").scl(2.6, 1).scl(2.62, 0)
    burst(m, 14, [0, 1, 0], [("liquid", "#7B3FB0", 0.85), GLOW("#B36BFF", 0.8)], speed=(4, 10), up=(10, 18), size=(0.6, 1.4),
          t0=2.55, life=(0.5, 0.7), name="slime")


@fx("plantfood_feasting", 3.0)
def plantfood_feasting(m):
    leaf, dleaf = ("leaf", "#3FA34D"), ("leaf", "#2A7A36")
    red, spot, white = ("skin", "#D23A3A"), ("plain", "#FFFFFF"), ("plain", "#FFFFFF")
    pot = m.bone("soil", [0, 0, 0])
    pot.box([0, 0.4, 0], [10, 0.8, 10], ("stone", "#5A3A22"))
    for i in range(6):
        a = math.tau * i / 6
        pot.box([math.cos(a) * 5.5, 0.6, math.sin(a) * 5.5], [3, 1.2, 3], ("stone", "#6B4A2E"))
    pot.appear(0, 0.2).scl(2.7, 1).scl(3.0, 0)
    plant = m.bone("plant", [0, 0, 0])
    stem = plant
    for j in range(6):  # стебель изгибается
        st = stem.bone(f"stem{j}", [0, j * 3.6, 0])
        st.box([0, j * 3.6 + 1.8, 0], [2.4 - j * 0.15, 3.8, 2.4 - j * 0.15], leaf if j % 2 else dleaf)
        st.rot(0, (0, 0, 0))
        for t in (0.6, 1.2, 1.8, 2.4):
            st.rot(t, (math.sin(t * 3 + j) * 5, 0, math.cos(t * 2 + j) * 4), "catmullrom")
        stem = st
    for s in (-1, 1):  # листья у основания
        lf = plant.bone(f"leaf{s}", [s * 1, 1, 0])
        lf.box([s * 4.5, 1.5, 0], [8, 0.6, 3.5], leaf, rot=[0, 0, s * 15])
        lf.box([s * 8.5, 2.6, 0], [2, 0.6, 2.5], dleaf, rot=[0, 0, s * 35])
        lf.rot(0, (0, 0, -s * 40)).rot(0.6, (0, 0, 0), "catmullrom")
    head = stem.bone("head", [0, 22, 0])
    top = head.bone("top", [0, 22, 4])
    top.box([0, 25, -2], [12, 5, 12], red)
    top.box([0, 27.7, -2], [10, 0.6, 10], red)
    for i in range(5):
        top.box([-4.8 + i * 2.4, 22, -7.6], [1, 2.2, 1], white, rot=[0, 0, 45])
    for p in ((-3, -4), (2, -1), (-1, 2), (3, 3), (-4, 1)):
        top.box([p[0], 27.9, -2 + p[1]], [1.6, 0.4, 1.6], spot)
    bot = head.bone("bot", [0, 22, 4])
    bot.box([0, 19.5, -2], [12, 5, 12], red)
    for i in range(5):
        bot.box([-4.8 + i * 2.4, 22.1, -7.6], [1, 2.2, 1], white, rot=[0, 0, 45])
    bot.box([0, 21.8, -2], [10, 0.4, 10], ("plain", "#7A1020"))
    for s in (-1, 1):
        head.box([s * 6.5, 22, 0], [2.6, 1, 6], leaf, rot=[0, 0, s * 25])
    plant.scl(0, (1, 0, 1)).scl(0.5, (1, 1.08, 1), "catmullrom").scl(0.65, 1).scl(2.6, 1).scl(3.0, (1, 0, 1))
    head.rot(0, (0, 0, 0)).rot(0.6, (-15, 0, 0)).rot(0.75, (30, 0, 0)).rot(1.0, (0, 0, 0)).rot(1.35, (20, 0, 0)).rot(1.6, (0, 0, 0))
    for t in (0.6, 1.25, 1.85, 2.3):
        top.rot(t - 0.15, (-45, 0, 0), "catmullrom").rot(t, (0, 0, 0)).rot(t + 0.12, (-8, 0, 0)).rot(t + 0.2, (0, 0, 0))
        bot.rot(t - 0.15, (35, 0, 0), "catmullrom").rot(t, (0, 0, 0)).rot(t + 0.12, (6, 0, 0)).rot(t + 0.2, (0, 0, 0))
    burst(m, 20, [0, 24, -6], [("leaf", "#9EEA6A"), ("plain", "#FFFFFF"), red], speed=(8, 14), up=(6, 14), size=(0.6, 1.4),
          t0=0.7, name="crumb")


# ---------------------------------------------------------------- KO и аркада
def star(parent, c, s, col, name):
    b = parent.bone(name, c)
    b.box(c, [s, s * 0.34, s * 0.34], col)
    b.box(c, [s * 0.34, s, s * 0.34], col)
    b.box(c, [s * 0.7, s * 0.7, s * 0.3], col, rot=[0, 0, 45])
    return b


@fx("knockout_ko", 2.6)
def knockout_ko(m):
    stars = m.bone("stars", [0, 33, 0])
    for i in range(6):
        a = math.tau * i / 6
        c = [math.cos(a) * 7, 33 + math.sin(a * 2) * 1.2, math.sin(a) * 7]
        s = star(stars, c, 3, ("glow", "#FFE14D", 0.95), f"star{i}")
        s.rot(0, (0, 0, 0)).rot(2.6, (0, 0, 720))
    stars.appear(0, 0.35).rot(0, (0, 0, 0)).rot(2.6, (0, 900, 0)).scl(2.2, 1).scl(2.5, 0)
    swirl = ring(m, [0, 31, 0], 5, 14, GLOW("#FFFFFF", 0.7), size=(1.2, 0.3, 0.6), name="dizzy")
    swirl.appear(0.1, 0.4).rot(0, (0, 0, 0)).rot(2.6, (0, -900, 0)).scl(2.2, 1).scl(2.5, 0)
    ko = text(m.root, "KO!", [0, 45, -2], 2.4, ("plain", "#FF3B3B"), name="ko", depth=2.4)
    out = text(m.root, "KO!", [0, 45, -0.6], 2.4, ("plain", "#FFFFFF"), name="kooutline", depth=1.2)
    out2 = text(m.root, "KO!", [0.6, 44.4, 0.2], 2.4, ("plain", "#7A1010"), name="koshadow", depth=1.2)
    for b in (ko, out, out2):
        b.scl(0, 0, "step").scl(0.3, 0).scl(0.45, 1.5, "catmullrom").scl(0.58, 0.9).scl(0.7, 1.05).scl(0.8, 1).scl(2.2, 1).scl(2.45, 0)
        b.rot(0.3, (0, 0, -25)).rot(0.55, (0, 0, 10)).rot(0.7, (0, 0, -4)).rot(0.85, (0, 0, 0))
        b.pos(0.8, (0, 0, 0)).pos(1.5, (0, 1.5, 0), "catmullrom").pos(2.2, (0, 0, 0), "catmullrom")
    burst(m, 20, [0, 44, -2], [("glow", "#FFE14D", 0.95), ("plain", "#FFFFFF"), ("plain", "#FF8A3B")], speed=(10, 20),
          up=(6, 14), size=(0.8, 1.6), t0=0.4, name="pop")
    shockwave(m, [0, 1, 0], GLOW("#FFE14D", 0.85), 0.1, 0.6, 22)
    body = victim(m)
    body.rot(0, (0, 0, 0)).rot(0.3, (0, 0, 8)).rot(0.6, (0, 0, -6)).rot(1.0, (90, 0, 0), "catmullrom")
    body.scl(2.2, 1).scl(2.5, 0)


@fx("arcade_gameover", 3.0)
def arcade_gameover(m):
    screen = m.bone("screen", [0, 36, 0])
    screen.box([0, 36, 1.4], [36, 28, 0.6], ("plain", "#0A0A14"))
    for s in (-1, 1):
        screen.box([0, 36 + s * 14.5, 1.2], [38, 1.4, 1.4], ("metal", "#3B6BFF"))
        screen.box([s * 18.5, 36, 1.2], [1.4, 30, 1.4], ("metal", "#3B6BFF"))
    for gy in range(0, 26, 2):  # строки развёртки
        screen.box([0, 23.5 + gy, 1.05], [35, 0.25, 0.1], ("glow", "#1A2A4A", 0.6))
    screen.scl(0, (1, 0, 1)).scl(0.2, (1, 0.05, 1)).scl(0.35, 1, "catmullrom").scl(2.6, 1).scl(2.75, (1, 0.04, 1)).scl(2.85, 0)
    t1 = text(m.root, "GAME", [0, 41, 0.5], 2, ("glow", "#FF3B3B", 0.95), name="game", depth=1.2)
    t2 = text(m.root, "OVER", [0, 30, 0.5], 2, ("glow", "#FF3B3B", 0.95), name="over", depth=1.2)
    for k, b in enumerate((t1, t2)):
        b.scl(0, 0, "step").scl(0.45 + k * 0.25, 0).scl(0.5 + k * 0.25, 1, "step")
        for i in range(6):
            b.scl(1.3 + i * 0.22, 0 if i % 2 else 1, "step")
        b.scl(2.6, 1).scl(2.7, 0, "step")
    coins = burst(m, 12, [0, 4, 0], [("brass", "#FFD93B"), ("brass", "#F5B800")], speed=(6, 12), up=(18, 28), size=(2, 2.6),
                  t0=0.4, life=(1.0, 1.4), spin=720, name="coin", flat=True)
    body = victim(m)
    for i, t in enumerate((0.3, 0.4, 0.5, 0.6, 0.7)):  # тело "мигает" как персонаж в аркаде и пропадает
        body.scl(t, 1 if i % 2 else 0, "step")
    body.scl(0.8, 0, "step")
    burst(m, 26, [0, 16, 0], [("digital", c) for c in ("#FF3B3B", "#FFE14D", "#3BB8FF", "#FFFFFF")], speed=(10, 20), up=(8, 18),
          size=(1.4, 2.2), t0=0.75, life=(0.8, 1.1), spin=0, name="px")


# ---------------------------------------------------------------- звук и цифра
@fx("sound_wave_disperse", 2.4)
def sound_wave_disperse(m):
    cols = ["#B36BFF", "#7F5BFF", "#E3B8FF", "#5B8CFF"]
    spk = m.bone("speakers", [0, 0, 0])
    for sx in (-13, 13):
        spk.box([sx, 9, 1], [8, 18, 6], ("metal", "#22222A"))
        for rad, y in ((3, 6.5), (1.8, 13.5)):
            spk.box([sx, y, -2.1], [rad * 2, rad * 2, 0.4], ("metal", "#3A3A46"))
            spk.box([sx, y, -2.4], [rad * 1.2, rad * 1.2, 0.4], ("plain", "#101014"))
    spk.appear(0, 0.25).scl(2.1, 1).scl(2.4, 0)
    for t in [0.3 + i * 0.25 for i in range(7)]:
        spk.scl(t, 1.05).scl(t + 0.08, 1)
    for k in range(7):
        b = m.bone(f"wave{k}", [0, 16, 0])
        n = 22
        for i in range(n):
            a = math.tau * i / n
            b.box([math.cos(a) * 4, 16 + math.sin(a) * 4, -2], [1.6, 0.6, 0.6], GLOW(cols[k % 4], 0.8), rot=[0, 0, math.degrees(a) + 90])
        t0 = 0.3 + k * 0.25
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.02, 1).scl(t0 + 0.9, (6, 6, 1)).scl(t0 + 0.92, 0)
        b.pos(t0, (0, 0, 0)).pos(t0 + 0.9, (0, 0, -14))
    bars = m.bone("eq", [0, 0, 0])
    r = m.rng
    for i in range(9):
        c = [-12 + i * 3, 0, -6]
        bb = bars.bone(f"bar{i}", c)
        bb.box([c[0], 4, c[2]], [2, 8, 2], ("glow", cols[i % 4], 0.9))
        for k in range(12):
            bb.scl(k * 0.2, (1, r.uniform(0.2, 1.7), 1), "catmullrom")
    bars.appear(0, 0.2).scl(2.1, 1).scl(2.4, 0)
    body = victim(m)
    for k in range(8):
        body.scl(0.3 + k * 0.12, (1 + (0.06 if k % 2 else -0.04), 1 - (0.05 if k % 2 else 0), 1))
    body.scl(1.3, 1).scl(1.4, (1.2, 0.8, 1.2)).scl(1.5, 0)


@fx("digital_disintegration", 2.6)
def digital_disintegration(m):
    cols = [("digital", c) for c in ("#00FF88", "#00D4FF", "#B6FFDA", "#0A7A4A")]
    r = m.rng
    idx = 0
    for gy in range(11):
        for gx in range(-2, 3):
            if gy > 8 and abs(gx) > 1:
                continue
            c = [gx * 2.9, 1.5 + gy * 2.9, 0]
            b = m.bone(f"px{idx}", c)
            idx += 1
            b.box(c, [2.7, 2.7, 2.7], r.choice(cols))
            t0 = 0.3 + gy * 0.11 + r.uniform(0, 0.2)
            b.pos(0, (0, 0, 0), "step").pos(t0 - 0.2, (r.choice([-1.5, 1.5]), 0, 0), "step").pos(t0 - 0.12, (0, 0, 0), "step")
            b.pos(t0, (0, 0, 0)).pos(t0 + 0.9, (r.uniform(-5, 5), r.uniform(22, 36), r.uniform(-5, 5)), "catmullrom")
            b.scl(t0 + 0.5, 1).scl(t0 + 0.9, 0)
            b.rot(t0, (0, 0, 0)).rot(t0 + 0.9, (0, r.choice([90, -90, 180]), 0), "step")
    scan = m.bone("scan", [0, 0, 0])
    scan.box([0, 0.5, 0], [20, 0.5, 20], GLOW("#00FF88", 0.6))
    scan.box([0, 0.5, 0], [16, 0.6, 0.6], ("glow", "#FFFFFF", 0.95))
    scan.pos(0.2, (0, 0, 0)).pos(1.8, (0, 36, 0)).life(0.1, 0.2, 1.8, 1.9)
    rise(m, 26, 8, [("digital", "#00FF88"), GLOW("#00FF88", 0.8)], height=(20, 40), size=(0.6, 1), t0=0.4, life=(0.8, 1.4),
         spin=0, name="bit")


# ---------------------------------------------------------------- песок и пепел
@fx("quicksand", 3.2)
def quicksand(m):
    sand = [("stone", c) for c in ("#D9B86C", "#C9A458", "#E8CD8A", "#B48E44")]
    for k in range(4):
        rg = ring(m, [0, 0.2 + k * 0.08, 0], 3 + k * 3.2, 10 + k * 6, sand[k], size=(3, 0.45, 2.6), name=f"swirl{k}")
        rg.appear(0, 0.4).scl(2.8, 1).scl(3.2, 0)
        rg.rot(0, (0, 0, 0)).rot(3.2, (0, (900 - k * 180), 0))
    pit = m.bone("pit", [0, 0, 0])
    pit.box([0, 0.1, 0], [6, 0.3, 6], ("stone", "#6B5228"))
    pit.appear(0, 0.4).scl(2.8, 1).scl(3.2, 0)
    body = victim(m)
    body.pos(0.3, (0, 0, 0)).pos(1.2, (0, -12, 0), "catmullrom").pos(1.5, (0, -10, 0), "catmullrom").pos(2.4, (0, -36, 0), "catmullrom")
    for k in range(8):
        body.rot(0.3 + k * 0.27, (0, k * 25, 6 if k % 2 else -6), "catmullrom")
    body.scl(2.4, 1).scl(2.45, 0)
    for s in (-1, 1):  # руки тянутся вверх
        arm = m.bone(f"hand{s}", [s * 2, 0, 0])
        arm.box([s * 2, 3, 0], [2, 6, 2], ("cloth", "#C9A88A"))
        arm.life(2.0, 2.15, 2.6, 2.9)
        arm.pos(2.0, (0, -5, 0)).pos(2.3, (0, 0, 0), "catmullrom").pos(2.9, (0, -7, 0), "catmullrom")
        arm.rot(2.0, (0, 0, s * 15)).rot(2.4, (0, 0, -s * 10)).rot(2.8, (0, 0, s * 15))
    rise(m, 22, 11, sand, height=(3, 9), size=(0.6, 1.4), t0=0.2, life=(0.8, 1.4), y0=(0.5, 2), name="gr")
    puff(m, 8, [0, 2, 0], 8, [("glow", "#E8CD8A", 0.4)], 0.3, (1.0, 1.6), height=6, size=(3, 5), name="dust")


@fx("dissolve_into_ash", 3.0)
def dissolve_into_ash(m):
    r = m.rng
    ash = [("ash", c) for c in ("#3A3A3A", "#555555", "#2A2A2A", "#7A7A7A", "#1E1E1E")]
    idx = 0
    edge = m.bone("edge", [0, 0, 0])
    edge.box([0, 0, 0], [10, 0.6, 6], GLOW("#FF6A00", 0.95))
    edge.pos(0.3, (0, 34, 0)).pos(2.1, (0, 0, 0)).life(0.25, 0.35, 2.0, 2.15)  # тлеющая кромка идёт сверху вниз
    for gy in range(11):
        for gx in range(-2, 3):
            if gy > 8 and abs(gx) > 1:
                continue
            c = [gx * 2.9, 1.5 + gy * 2.9, 0]
            b = m.bone(f"a{idx}", c)
            idx += 1
            b.box(c, [2.75, 2.75, 2.75], r.choice(ash))
            t0 = 0.3 + (10 - gy) * 0.16 + r.uniform(0, 0.15)
            ember = b.bone(f"e{idx}", c)
            ember.box([c[0], c[1], c[2] - 1.45], [1.4, 1.4, 0.2], GLOW("#FF8A00", 0.95))
            ember.life(t0 - 0.25, t0 - 0.15, t0 + 0.2, t0 + 0.4)
            L = r.uniform(1.2, 1.8)
            b.pos(t0, (0, 0, 0)).pos(t0 + L, (r.uniform(-4, 12), r.uniform(10, 26), r.uniform(-6, 6)), "catmullrom")
            b.rot(t0, (0, 0, 0)).rot(t0 + L, (r.uniform(-200, 200), r.uniform(-200, 200), 0))
            b.scl(t0, 1).scl(t0 + 0.25, 0.6).scl(t0 + L, 0)
    pile = m.bone("pile", [0, 0, 0])
    pile.box([0, 0.6, 0], [10, 1.2, 8], ash[0])
    pile.box([1, 1.4, 0], [5, 0.8, 4], ash[1])
    pile.box([-2, 1.3, 1], [1.2, 0.4, 1.2], GLOW("#FF6A00", 0.9))
    pile.appear(1.6, 2.2).scl(2.6, 1).scl(3.0, 0)


# ---------------------------------------------------------------- природа, мороз, кислота, чернила
@fx("nature_reclaim", 3.2)
def nature_reclaim(m):
    r = m.rng
    grass = m.bone("grass", [0, 0, 0])
    for i in range(46):
        a = r.uniform(0, math.tau)
        rr = r.uniform(1, 12)
        h = r.uniform(2, 6.5)
        grass.box([math.cos(a) * rr, h / 2, math.sin(a) * rr], [0.8, h, 0.8], ("leaf", r.choice(["#4CAF50", "#3E8E41", "#6CC66F"])),
                  rot=[r.uniform(-12, 12), 0, r.uniform(-12, 12)])
    grass.box([0, 0.15, 0], [20, 0.3, 20], ("leaf", "#3E7A2E"))
    grass.scl(0, (1, 0, 1)).scl(0.7, (1, 1.1, 1), "catmullrom").scl(0.85, 1).scl(2.8, 1).scl(3.2, (1, 0, 1))
    body = victim(m)
    body.scl(0.4, 1).scl(1.8, (1, 0.02, 1), "catmullrom").scl(1.85, 0)
    flowers = ["#FF6FA8", "#FFD93B", "#FFFFFF", "#B36BFF", "#FF8A3B"]
    for k in range(5):
        a = math.tau * k / 5 + 0.4
        base = [math.cos(a) * 5, 0, math.sin(a) * 5]
        vine = m.bone(f"vine{k}", base)
        top = 18 + k * 3
        for j in range(int(top / 3.4)):
            y = j * 3.4
            vine.box([base[0] + math.sin(j * 0.9 + k) * 1.4, y + 1.7, base[2]], [1.3, 3.6, 1.3], ("leaf", "#2E7D32"))
            if j % 2:
                vine.box([base[0] + 1.8 * (1 if j % 4 == 1 else -1), y + 2, base[2]], [2.8, 0.4, 1.8], ("leaf", "#66BB6A"))
        fl = vine.bone(f"flower{k}", [base[0], top, base[2]])
        for p in range(5):
            pa = math.tau * p / 5
            fl.box([base[0] + math.cos(pa) * 1.6, top, base[2] + math.sin(pa) * 1.6], [2, 0.5, 2], ("paper", flowers[k]))
        fl.box([base[0], top + 0.3, base[2]], [1.4, 0.8, 1.4], ("plain", "#FFE680"))
        fl.scl(0, 0, "step").scl(1.5 + k * 0.1, 0).scl(1.9 + k * 0.1, 1.2, "catmullrom").scl(2.0 + k * 0.1, 1)
        vine.scl(0, (1, 0, 1)).scl(0.4 + k * 0.1, (1, 0, 1)).scl(1.6 + k * 0.1, 1, "catmullrom").scl(2.8, 1).scl(3.2, (1, 0, 1))
        vine.rot(1.8, (0, 0, 0)).rot(2.4, (0, 0, (k % 2 * 2 - 1) * 5), "catmullrom").rot(3.0, (0, 0, 0), "catmullrom")
    rise(m, 20, 10, [GLOW("#CDDC39", 0.85), GLOW("#FFE680", 0.85), ("paper", "#FF6FA8")], height=(10, 26), size=(0.5, 1),
         t0=1.2, life=(1.2, 1.8), name="pollen")


@fx("kfx_frost_infection", 3.0)
def kfx_frost_infection(m):
    r = m.rng
    ice = [("ice", c, 0.85) for c in ("#BFEFFF", "#8FD8F5", "#E8FBFF", "#6FC2E8")]
    frost = m.bone("frost", [0, 0, 0])
    for i in range(16):
        a = math.tau * i / 16
        frost.box([math.cos(a) * 7, 0.2, math.sin(a) * 7], [5, 0.3, 5], ("ice", "#E8FBFF", 0.8), rot=[0, -math.degrees(a), 0])
    frost.scl(0, 0).scl(0.6, 1, "catmullrom").scl(2.6, 1).scl(3.0, 0)
    for i in range(18):
        a = math.tau * i / 18 + r.uniform(-0.1, 0.1)
        rr = r.uniform(4, 12)
        base = [math.cos(a) * rr, 0, math.sin(a) * rr]
        h = r.uniform(7, 17) * (1.25 - rr / 14)
        b = m.bone(f"spike{i}", base)
        tilt = [-math.sin(a) * 18, 0, math.cos(a) * 18]
        b.box([base[0], h / 2, base[2]], [2, h, 2], r.choice(ice), rot=tilt)
        b.box([base[0], h * 0.3, base[2]], [3.2, h * 0.5, 3.2], r.choice(ice), rot=tilt)
        t0 = rr / 12 * 0.8
        b.scl(0, (1, 0, 1)).scl(t0, (1, 0, 1)).scl(t0 + 0.25, (1, 1.12, 1), "catmullrom").scl(t0 + 0.35, 1) \
            .scl(2.3, 1).scl(2.5, (1.3, 0, 1.3))
    body = humanoid(m.root, ("ice", "#9ED8F0", 0.9), ("ice", "#CFEFFF", 0.9), legs=("ice", "#8FD8F5", 0.9))
    body.box([0, 32.5, 0], [9, 1.5, 9], ("ice", "#FFFFFF"))
    body.scl(0, 0, "step").scl(0.5, 0).scl(0.55, 1).scl(2.3, 1).scl(2.32, 0)
    for k, t in enumerate((1.9, 2.0, 2.1, 2.2)):
        body.rot(t, (0, 0, 2 if k % 2 else -2))
    burst(m, 36, [0, 16, 0], ice, speed=(12, 26), up=(8, 22), size=(1.2, 3.2), t0=2.3, life=(0.6, 0.8), name="sh")
    rise(m, 24, 12, [GLOW("#FFFFFF", 0.85), GLOW("#E8FBFF", 0.8)], height=(10, 22), size=(0.5, 1), t0=0.2, life=(1.2, 2.0), name="snow")


@fx("kfx_acidic_corrosion", 3.0)
def kfx_acidic_corrosion(m):
    acid = [("acid", c, 0.85) for c in ("#7CFF3B", "#4FD11E", "#B8FF7A", "#2E9A0E")]
    puddle = m.bone("acid", [0, 0, 0])
    for i in range(14):
        a = math.tau * i / 14
        puddle.box([math.cos(a) * 7, 0.3, math.sin(a) * 7], [6, 0.6, 6], acid[i % 4])
    puddle.box([0, 0.4, 0], [12, 0.7, 12], acid[0])
    puddle.scl(0, 0).scl(0.8, 1.3, "catmullrom").scl(2.6, 1.3).scl(3.0, 0)
    body = victim(m)
    r = m.rng
    for i in range(22):
        c = [r.uniform(-7, 7), r.uniform(1, 30), -2.4]
        s = body.bone(f"burn{i}", c)
        s.box(c, [r.uniform(1.5, 3), r.uniform(1.5, 3), 0.6], r.choice([("ash", "#3A5A10"), ("acid", "#7CFF3B"), ("ash", "#20300A")]))
        s.appear(r.uniform(0.1, 1.0), 1.2)
    body.scl(0.8, 1).scl(2.0, (0.8, 0.05, 0.8), "catmullrom").scl(2.05, 0)
    for i in range(16):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 8)
        c = [math.cos(a) * rr, 1, math.sin(a) * rr]
        b = m.bone(f"bub{i}", c)
        blob(b, c, 1.8, GLASS("#B8FF7A", 0.5))
        t0 = r.uniform(0.4, 2.2)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.3, 1.4, "catmullrom").scl(t0 + 0.35, 0)
    puff(m, 12, [0, 6, 0], 7, [("glow", "#B8FF7A", 0.35), ("glow", "#7CFF3B", 0.3)], 0.6, (1.2, 1.8), height=18, name="fume")


@fx("kfx_ink_blots", 2.8)
def kfx_ink_blots(m):
    r = m.rng
    ink = [("liquid", c) for c in ("#0B0B12", "#1A1A2A", "#22223A")]
    for i in range(12):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 11)
        c = [math.cos(a) * rr, 0.2, math.sin(a) * rr]
        b = m.bone(f"blot{i}", c)
        s = r.uniform(3, 7)
        b.box(c, (s, 0.4, s * 0.8), r.choice(ink), rot=[0, r.uniform(0, 90), 0])
        b.box([c[0] + s * 0.4, 0.25, c[2]], (s * 0.5, 0.45, s * 0.4), r.choice(ink))
        for d in range(3):  # брызги вокруг кляксы
            da = r.uniform(0, math.tau)
            b.box([c[0] + math.cos(da) * s * 0.8, 0.2, c[2] + math.sin(da) * s * 0.8], (0.8, 0.35, 0.8), ink[0])
        t0 = r.uniform(0.3, 1.2)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.12, 1.25).scl(t0 + 0.25, 1).scl(2.4, 1).scl(2.8, 0)
    body = humanoid(m.root, ("liquid", "#14141E"), ("liquid", "#1E1E2C"), face="facehollow", legs=("liquid", "#14141E"))
    body.scl(0, 1).scl(0.4, 1).scl(0.55, (1.05, 0.95, 1.05)).scl(1.4, (1.4, 0.04, 1.4), "catmullrom").scl(1.45, 0)
    for i in range(10):
        c = [r.uniform(-5, 5), r.uniform(8, 28), -2.4]
        d = m.bone(f"drip{i}", c)
        d.box(c, [1, 2.2, 1], ink[0])
        t0 = r.uniform(0.3, 1.2)
        d.life(t0, t0 + 0.1, t0 + 0.4, t0 + 0.45).pos(t0, (0, 0, 0)).pos(t0 + 0.45, (0, -c[1], 0), "catmullrom")
    burst(m, 26, [0, 18, 0], ink, speed=(8, 18), up=(10, 18), size=(1, 2.4), t0=0.3, life=(0.8, 1.2), name="drop")


# ---------------------------------------------------------------- оригами и тетрис
@fx("kfx_origami_fold", 3.2)
def kfx_origami_fold(m):
    paper = [("paper", c) for c in ("#FFFFFF", "#F2EFE8", "#E8E3D8")]
    red = ("paper", "#FF6F6F")
    body = victim(m)
    body.scl(0, 1).scl(0.3, 1).scl(0.6, (1, 1, 0.05), "catmullrom").scl(0.62, 0)  # человек "сплющивается" в лист
    sheet = m.bone("sheet", [0, 16, 0])
    for gx in range(4):
        for gy in range(6):
            sheet.box([-6 + gx * 4, 6 + gy * 4, 0], [3.9, 3.9, 0.3], paper[(gx + gy) % 2])
    sheet.scl(0, 0, "step").scl(0.55, 0).scl(0.62, 1)
    sheet.rot(0.62, (0, 0, 0)).rot(0.9, (90, 0, 0), "catmullrom").rot(1.15, (90, 0, 45), "catmullrom")
    sheet.scl(0.9, (1, 1, 1)).scl(1.1, (0.5, 0.5, 1)).scl(1.25, 0)
    crane = m.bone("crane", [0, 14, 0])
    crane.box([0, 14, 0], [4, 3.6, 8], paper[0], rot=[0, 0, 45])
    crane.box([0, 15.5, 0], [1.4, 2.5, 7], paper[1])
    neck = crane.bone("neck", [0, 15, -4])
    neck.box([0, 18, -6.2], [1, 7, 1.2], paper[1], rot=[-35, 0, 0])
    neck.box([0, 21.4, -8.4], [1, 1.2, 2.6], red)
    tail = crane.bone("tail", [0, 15, 4])
    tail.box([0, 18, 6.2], [1, 7, 1.2], paper[1], rot=[35, 0, 0])
    for s in (-1, 1):
        w = crane.bone(f"w{s}", [s * 1.5, 15.5, 0])
        w.box([s * 5, 15.5, 0], [8, 0.3, 6.5], paper[2], rot=[0, 0, -s * 6])
        w.box([s * 10.5, 15.5, 0.5], [4, 0.3, 4], paper[0], rot=[0, 0, -s * 14])
        w.rot(0, (0, 0, s * 90)).rot(1.2, (0, 0, s * 90)).rot(1.6, (0, 0, 0), "catmullrom")
        for k in range(7):
            w.rot(1.8 + k * 0.2, (0, 0, s * (30 if k % 2 else -22)), "catmullrom")
    neck.rot(1.2, (45, 0, 0)).rot(1.5, (0, 0, 0), "catmullrom")
    tail.rot(1.2, (-45, 0, 0)).rot(1.5, (0, 0, 0), "catmullrom")
    crane.scl(0, 0, "step").scl(1.1, 0).scl(1.35, 1.15, "catmullrom").scl(1.45, 1)
    crane.pos(1.6, (0, 0, 0)).pos(3.2, (8, 34, 12), "catmullrom")
    crane.rot(1.6, (0, 0, 0)).rot(2.2, (-10, 30, 0), "catmullrom").rot(3.2, (-20, 200, 0), "catmullrom")
    crane.scl(2.9, 1).scl(3.2, 0)
    burst(m, 10, [0, 16, 0], [("paper", "#FFFFFF")], speed=(6, 12), up=(4, 10), size=(1, 1.6), t0=1.1, life=(0.6, 0.9),
          gravity=8, flat=True, name="scrap")


@fx("tertis_smash", 3.0)
def tertis_smash(m):
    shapes = [("#00E5FF", [(0, 0), (1, 0), (2, 0), (3, 0)]), ("#FFE500", [(0, 0), (1, 0), (0, 1), (1, 1)]),
              ("#B000FF", [(0, 0), (1, 0), (2, 0), (1, 1)]), ("#00E040", [(1, 0), (2, 0), (0, 1), (1, 1)]),
              ("#FF2A2A", [(0, 0), (1, 0), (1, 1), (2, 1)]), ("#FF8A00", [(0, 0), (1, 0), (2, 0), (2, 1)]),
              ("#2A5BFF", [(0, 0), (0, 1), (1, 0), (2, 0)])]
    px = 4
    placements = [(0, -8, 0), (1, 4, 0), (2, -4, 4), (3, 2, 4), (4, -8, 8), (5, 2, 8), (6, -6, 12)]
    for n, (si, x0, y0) in enumerate(placements):
        col, cells = shapes[si]
        b = m.bone(f"piece{n}", [x0, y0 + 2, 0])
        for (cx, cy) in cells:
            c = [x0 + cx * px + 2, y0 + cy * px + 2, 0]
            b.box(c, [px * 0.96, px * 0.96, px * 0.96], ("plain", col))
            b.box([c[0], c[1], c[2] - px * 0.49], [px * 0.5, px * 0.5, 0.15], ("glow", "#FFFFFF", 0.5))
        t0 = n * 0.24
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.01, 1)
        b.pos(t0, (0, 44, 0)).pos(t0 + 0.12, (0, 30, 0), "step").pos(t0 + 0.2, (0, 18, 0), "step").pos(t0 + 0.28, (0, 6, 0), "step") \
            .pos(t0 + 0.34, (0, 0, 0))
        b.rot(t0, (0, 0, 90)).rot(t0 + 0.12, (0, 0, 0), "step")
        b.scl(t0 + 0.34, (1.08, 0.9, 1.08)).scl(t0 + 0.42, 1)
        b.scl(2.0, 1).scl(2.1, (1.2, 0.2, 1.2)).scl(2.2, 0)
    for k in range(3):
        flash = m.bone(f"flash{k}", [0, 2 + k * 4, 0])
        flash.box([0, 2 + k * 4, -2.4], [26, 3.8, 1], ("glow", "#FFFFFF", 0.85))
        flash.life(1.85 + k * 0.05, 1.95 + k * 0.05, 2.05 + k * 0.05, 2.2 + k * 0.05)
    body = victim(m)
    body.pos(0.9, (0, 0, 0)).pos(1.25, (0, -2, 0)).scl(1.2, 1).scl(1.4, (1.2, 0.15, 1.2)).scl(1.45, 0)
    burst(m, 30, [0, 6, 0], [("plain", s[0]) for s in shapes], speed=(10, 22), up=(10, 20), size=(1.4, 2.4), t0=2.1,
          life=(0.7, 0.9), spin=0, name="bit")
