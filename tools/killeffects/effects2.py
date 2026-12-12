"""Вторая волна: переделанные эффекты (полупрозрачность, скруглённые формы, больше деталей и плавности).
Регистрирует поверх effects.py те же id."""
import math
from effects import EFFECTS, fx
from bblib import burst, rise, ring, shockwave, humanoid, text, blob

GLASS = lambda c, a=0.45: ("glass", c, a)
GLOW = lambda c, a=0.55: ("glow", c, a)


def halo(m, c, size, color, t_in, t_out, alpha=0.3, name="halo", pulse=0.0):
    """Мягкий светящийся ореол: два вложенных полупрозрачных шара."""
    b = m.bone(name, c)
    blob(b, c, size, GLOW(color, alpha))
    blob(b, c, size * 0.65, GLOW(color, min(1, alpha * 1.8)))
    b.appear(t_in, t_in + 0.25)
    if pulse:
        k = 0
        t = t_in + 0.25
        while t < t_out - 0.2:
            b.scl(t, 1 + (pulse if k % 2 else -pulse * 0.5), "catmullrom")
            t += 0.18
            k += 1
    b.scl(t_out - 0.15, 1).scl(t_out, 0)
    return b


# ---------------------------------------------------------------- акула
@fx("shark_attack", 3.0)
def shark_attack(m):
    water = [("liquid", "#2F7FD6", 0.85), ("liquid", "#4FA3F0", 0.85), ("liquid", "#9BD3FF", 0.8), ("glow", "#FFFFFF", 0.8)]
    pool = m.bone("pool", [0, 0, 0])
    for k, rad in enumerate((6, 10, 13)):
        for i in range(12 + k * 6):
            a = math.tau * i / (12 + k * 6)
            pool.box([math.cos(a) * rad, 0.2 + k * 0.05, math.sin(a) * rad], [4.5, 0.4, 3.5],
                     ("liquid", ["#1E5FB0", "#2C6FC2", "#4FA3F0"][k], 0.9), rot=[0, -math.degrees(a), 0])
    pool.box([0, 0.15, 0], [12, 0.3, 12], ("liquid", "#173F7A"))
    pool.appear(0, 0.35).scl(2.5, 1).scl(3.0, 0)
    pool.rot(0, (0, 0, 0)).rot(3.0, (0, 120, 0))

    sh = m.bone("shark", [0, 0, 0])
    gray, belly, dark = ("skin", "#7C8A96"), ("skin", "#E3E9ED"), ("skin", "#56636E")
    body = sh.bone("body", [0, 10, 0])
    # тело сужается к хвосту: три сегмента
    body.box([0, 12, -4], [11, 11, 10], gray)
    body.box([0, 8, -4], [10, 3, 9.5], belly)
    body.box([0, 12, 4], [9, 9, 8], gray)
    body.box([0, 8.6, 4], [8, 2.4, 7.5], belly)
    body.box([0, 23, -1], [1.6, 7, 6], dark, rot=[-25, 0, 0])  # спинной плавник
    for s in (-1, 1):  # грудные плавники и жабры
        body.box([s * 7.5, 8, -4], [6, 1, 4], dark, rot=[0, s * 20, -s * 25])
        for g in range(3):
            body.box([s * 5.6, 12, -6.5 + g * 1.4], [0.3, 4, 0.5], dark)
    tail = body.bone("tail", [0, 12, 8])
    tail.box([0, 12, 11], [6, 6, 7], gray)
    tail.box([0, 12, 15.5], [4, 4, 3], gray)
    tail.box([0, 17, 18], [1.4, 9, 4], dark, rot=[35, 0, 0])
    tail.box([0, 7.5, 18], [1.4, 6, 3.5], dark, rot=[-35, 0, 0])
    head = body.bone("head", [0, 13, -9])
    head.box([0, 15, -13], [10, 6, 9], gray)
    head.box([0, 15.5, -18], [8, 4, 2], gray)
    for i in range(5):
        head.box([-4 + i * 2, 11.6, -17], [1, 1.8, 1], ("plain", "#FFFFFF"), rot=[0, 0, 45])
    for s in (-1, 1):
        head.box([s * 5.05, 16.5, -14], [0.3, 2, 2], ("plain", "#F5F5F5"))
        head.box([s * 5.15, 16.5, -14.3], [0.3, 1.2, 1.2], ("plain", "#101010"))
    jaw = body.bone("jaw", [0, 11, -9])
    jaw.box([0, 10, -13], [9, 2.4, 9], belly)
    for i in range(5):
        jaw.box([-4 + i * 2, 11.7, -16.5], [1, 1.6, 1], ("plain", "#FFFFFF"), rot=[0, 0, 45])
    jaw.box([0, 11.3, -13], [7, 0.4, 7], ("plain", "#8A2030"))  # пасть изнутри
    # выныривает, кусает дважды, уходит под воду
    sh.pos(0, (0, -36, 0)).pos(0.45, (0, -10, 0), "catmullrom").pos(0.75, (0, 7, 0), "catmullrom") \
        .pos(1.3, (0, 4, 0), "catmullrom").pos(1.65, (0, 3, 0), "catmullrom").pos(2.3, (0, -42, 0), "catmullrom")
    sh.rot(0, (65, 0, 0)).rot(0.6, (15, 0, 0), "catmullrom").rot(1.0, (5, 0, 0), "catmullrom") \
        .rot(1.6, (-10, 0, 0), "catmullrom").rot(2.3, (-80, 0, 0), "catmullrom")
    for t, a in ((0.55, -30), (0.8, 0), (1.05, -25), (1.25, 0)):
        head.rot(t, (a, 0, 0), "catmullrom")
        jaw.rot(t, (-a * 1.3, 0, 0), "catmullrom")
    for k in range(10):
        tail.rot(k * 0.23, (0, 28 if k % 2 else -28, 0), "catmullrom")
    sh.scl(2.35, 1).scl(2.45, 0)
    burst(m, 22, [0, 2, 0], water, speed=(8, 18), up=(18, 32), t0=0.4, life=(0.8, 1.2), name="sp")
    burst(m, 16, [0, 2, 0], water, speed=(8, 16), up=(16, 26), t0=2.0, life=(0.6, 0.9), name="sp2")
    for k in range(2):
        shockwave(m, [0, 0.6, 0], ("liquid", "#9BD3FF", 0.8), 0.4 + k * 1.6, 1.0 + k * 1.6, 20, name=f"w{k}")


# ---------------------------------------------------------------- лёд и стекло
@fx("ice_shatter", 2.6)
def ice_shatter(m):
    ice = [("ice", c, 0.82) for c in ("#BFEFFF", "#8FD8F5", "#E8FBFF", "#6FC2E8")]
    blk = m.bone("ice", [0, 16, 0])
    for i in range(12):
        a = math.tau * i / 12
        h = 30 + (i % 3) * 3
        blk.box([math.cos(a) * 5.5, h / 2, math.sin(a) * 5.5], [4.6, h, 4.6], ice[i % 4], rot=[0, -math.degrees(a), 0])
    for i in range(6):  # кристаллы-сосульки сверху
        a = math.tau * i / 6
        blk.box([math.cos(a) * 3, 36, math.sin(a) * 3], [2.4, 6, 2.4], ice[(i + 1) % 4], rot=[math.cos(a) * 20, 0, math.sin(a) * 20])
    blk.box([0, 34, 0], [12, 3, 12], ice[2])
    blk.scl(0, (1, 0, 1)).scl(0.45, (1, 1.06, 1), "catmullrom").scl(0.55, 1).scl(1.1, 1).scl(1.12, 0)
    for k, t in enumerate((0.6, 0.68, 0.76, 0.84, 0.92, 1.0)):
        blk.rot(t, (0, 0, (2.5 if k % 2 else -2.5) * (k + 1) / 6))
    burst(m, 40, [0, 16, 0], ice, speed=(12, 28), up=(8, 24), size=(1.5, 4.5), t0=1.1, life=(1.0, 1.4), name="sh")
    rise(m, 18, 12, [GLOW("#FFFFFF", 0.7)], height=(6, 16), size=(0.6, 1.2), t0=1.1, life=(0.8, 1.2), name="fr")


@fx("glass_shatter", 2.4)
def glass_shatter(m):
    glass = [GLASS(c) for c in ("#D8F2FF", "#B8E4F7", "#EEF9FF", "#9AD0EA")]
    r = m.rng
    for gx in range(5):
        for gy in range(7):
            c = [-8 + gx * 4, 3 + gy * 4.6, -6]
            b = m.bone(f"pane{gx}_{gy}", c)
            b.box(c, [3.9, 4.5, 0.4], glass[(gx + gy) % 4])
            t0 = 0.55 + math.hypot(gx - 2, gy - 3.5) * 0.05 + r.uniform(0, 0.08)
            b.appear(0, 0.25)
            L = r.uniform(1.0, 1.4)
            dx, dz = (gx - 2) * r.uniform(2, 4), r.uniform(-12, -3)
            for k in range(6):
                tt = L * k / 5
                b.pos(t0 + tt, (dx * tt, max(-c[1] + 1, 4 * tt - 26 * tt * tt), dz * tt), "catmullrom")
            b.rot(t0 + L, (r.uniform(-240, 240), r.uniform(-240, 240), r.uniform(-90, 90)))
            b.scl(t0 + L * 0.8, 1).scl(t0 + L, 0)
    crack = m.bone("crack", [0, 16, -6.5])
    for i in range(9):
        a = math.tau * i / 9 + r.uniform(-0.2, 0.2)
        ln = r.uniform(7, 13)
        crack.box([math.cos(a) * ln / 2, 16 + math.sin(a) * ln / 2, -6.6], [ln, 0.35, 0.2], ("plain", "#FFFFFF"),
                  rot=[0, 0, math.degrees(a)])
    crack.scl(0, 0, "step").scl(0.35, 0).scl(0.42, 1.1).scl(0.5, 1).scl(0.56, 0)
    flash = m.bone("flash", [0, 16, -6.5])
    blob(flash, [0, 16, -6.5], 8, GLOW("#FFFFFF", 0.6))
    flash.life(0.5, 0.56, 0.6, 0.75)
    burst(m, 26, [0, 16, -6], [GLOW("#FFFFFF", 0.8), glass[0]], speed=(10, 22), up=(4, 12), size=(0.5, 1.1), t0=0.55, name="sp")


# ---------------------------------------------------------------- пузыри
@fx("bubble_burst", 2.8)
def bubble_burst(m):
    r = m.rng
    cols = ["#9EE3FF", "#C8F1FF", "#7ED0F5", "#E6FAFF", "#FFC8F5"]
    for i in range(18):
        c = [r.uniform(-9, 9), r.uniform(2, 18), r.uniform(-9, 9)]
        s = r.uniform(3, 7)
        b = m.bone(f"bub{i}", c)
        blob(b, c, s, GLASS(r.choice(cols), 0.32))
        b.box([c[0] - s * 0.22, c[1] + s * 0.22, c[2] - s * 0.5], [s * 0.22, s * 0.22, 0.2], ("plain", "#FFFFFF"))
        b.box([c[0] + s * 0.18, c[1] - s * 0.2, c[2] - s * 0.5], [s * 0.12, s * 0.12, 0.2], ("plain", "#FFFFFF"))
        t0 = r.uniform(0, 0.9)
        pop = t0 + r.uniform(1.0, 1.7)
        # покачивается, растёт, перед лопанием раздувается
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.3, 1.08, "catmullrom").scl(t0 + 0.45, 1).scl(pop - 0.12, 1.08) \
            .scl(pop - 0.05, 1.3).scl(pop, 0)
        dx, dz = r.uniform(-3, 3), r.uniform(-3, 3)
        for k in range(5):
            tt = (pop - t0) * k / 4
            b.pos(t0 + tt, (dx * k / 4 + math.sin(k * 1.7 + i) * 1.5, (pop - t0) * 14 * k / 4, dz * k / 4), "catmullrom")
        burst(m, 6, [c[0], c[1] + 14 * (pop - t0), c[2]], [GLASS("#C8F1FF", 0.6), ("plain", "#FFFFFF")], speed=(6, 12),
              up=(2, 6), size=(0.4, 0.8), t0=pop - 0.03, life=(0.3, 0.5), gravity=10, name=f"d{i}_")


# ---------------------------------------------------------------- призрачные
@fx("spectral_fade", 3.0)
def spectral_fade(m):
    ghost = humanoid(m.root, ("glow", "#CFE9FF", 0.5), ("glow", "#EAF6FF", 0.55), name="ghost", face="facehollow")
    tailb = ghost.bone("wisp", [0, 0, 0])
    for j in range(5):  # хвост-дымка вместо ног
        tailb.box([math.sin(j) * 1.5, -2 - j * 2.5, 0], [6 - j, 3, 3 - j * 0.4], ("glow", "#CFE9FF", 0.35))
    ghost.scl(0, 0, "step").scl(0.1, 0).scl(0.45, 1.05, "catmullrom").scl(0.6, 1).scl(2.0, 1).scl(2.8, (0.15, 1.5, 0.15))
    ghost.pos(0.3, (0, 0, 0)).pos(2.8, (0, 42, 0), "catmullrom")
    for k in range(7):
        ghost.rot(0.3 + k * 0.36, (0, k * 25, 6 if k % 2 else -6), "catmullrom")
    rise(m, 30, 8, [GLOW("#CFE9FF", 0.6), GLOW("#9EC9F0", 0.6), ("plain", "#FFFFFF")], height=(20, 42), size=(0.5, 1.2),
         t0=0.3, life=(1.2, 2.0), name="w")


@fx("astral_projection", 3.0)
def astral_projection(m):
    soul = humanoid(m.root, ("glow", "#8A6BFF", 0.5), ("glow", "#B8A6FF", 0.55), name="soul", face="facehollow")
    soul.scl(0, 0, "step").scl(0.2, 0).scl(0.6, 1.05, "catmullrom").scl(0.75, 1).scl(2.4, 1).scl(3.0, 0)
    soul.pos(0.2, (0, 0, 0)).pos(3.0, (0, 46, 0), "catmullrom")
    soul.rot(0.2, (0, 0, 0)).rot(3.0, (0, 360, 0), "catmullrom")
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55", name="husk")
    body.rot(0, (0, 0, 0)).rot(0.6, (0, 0, 0)).rot(1.1, (90, 0, 0), "catmullrom")  # тело падает
    body.scl(2.4, 1).scl(2.7, 0)
    cord = m.bone("cord", [0, 4, 0])
    for j in range(10):
        cord.box([math.sin(j * 0.8) * 1.2, 4 + j * 4, 0], [0.7, 4.2, 0.7], ("glow", "#E9E0FF", 0.7))
    cord.scl(0, 0, "step").scl(0.5, (1, 0, 1)).scl(2.2, (1, 1.15, 1), "catmullrom").scl(2.4, 0)
    stars = ring(m, [0, 40, 0], 12, 12, ("glow", "#FFFFFF", 0.9), size=(1, 1, 1), name="stars")
    stars.appear(0.4, 0.8).rot(0, (0, 0, 0)).rot(3.0, (0, -540, 0)).scl(2.6, 1).scl(3.0, 0)
    rise(m, 24, 8, [GLOW("#B8A6FF", 0.7), GLOW("#8A6BFF", 0.7), ("plain", "#FFFFFF")], height=(20, 44), size=(0.5, 1),
         t0=0.2, life=(1.2, 2.0), name="m")


@fx("hologram_flicker_out", 2.6)
def hologram_flicker_out(m):
    holo = humanoid(m.root, ("digital", "#3BE8FF", 0.55), ("digital", "#9BF5FF", 0.6), name="holo", face="facehollow")
    for gy in range(0, 34, 3):
        holo.box([0, gy + 0.5, -2.3], [9, 0.3, 0.2], ("glow", "#FFFFFF", 0.7))
    base = m.bone("base", [0, 0, 0])
    base.box([0, 0.5, 0], [13, 1, 13], ("metal", "#1B3B4A"))
    base.box([0, 1.1, 0], [9, 0.3, 9], ("glow", "#3BE8FF", 0.9))
    for s in (-1, 1):
        base.box([s * 6, 1.2, 0], [0.6, 0.6, 9], ("glow", "#9BF5FF", 0.9))
    base.appear(0, 0.2).scl(2.3, 1).scl(2.6, 0)
    cone = m.bone("cone", [0, 1, 0])
    cone.box([0, 18, 0], [10, 34, 10], ("glow", "#3BE8FF", 0.12))
    seq = [(0.0, 1), (0.6, 0), (0.66, 1), (0.9, 0), (0.95, 1), (1.3, 0), (1.34, 1), (1.45, 0), (1.5, 1)]
    for t, v in seq:
        holo.scl(t, 1 if v else (1, 0.02, 1), "step")
        cone.scl(t, 1 if v else 0.6, "step")
    holo.pos(0.6, (0, 0, 0), "step").pos(0.66, (1.5, 0, 0), "step").pos(0.75, (0, 0, 0), "step") \
        .pos(1.34, (-1.5, 0, 0), "step").pos(1.4, (0, 0, 0), "step")
    holo.scl(1.6, 1).scl(2.0, (0.02, 1, 0.02)).scl(2.1, 0)
    cone.scl(1.6, 1).scl(2.0, (0.05, 1, 0.05)).scl(2.1, 0)
    beam = m.bone("beam", [0, 0, 0])
    beam.box([0, 18, 0], [0.8, 36, 0.8], ("glow", "#9BF5FF", 0.9))
    beam.life(1.9, 2.0, 2.1, 2.3)
    burst(m, 16, [0, 18, 0], [("digital", "#3BE8FF"), ("digital", "#9BF5FF")], speed=(4, 10), up=(-2, 6), size=(0.6, 1),
          t0=2.0, gravity=0, life=(0.3, 0.5), name="px")


# ---------------------------------------------------------------- энергия
@fx("energy_dissipation", 2.4)
def energy_dissipation(m):
    core = m.bone("core", [0, 16, 0])
    blob(core, [0, 16, 0], 6, ("orb", "#9BF5FF"))
    blob(core, [0, 16, 0], 10, GLOW("#6BE8FF", 0.35))
    core.scl(0, 0).scl(0.35, 1.25, "catmullrom").scl(0.5, 0.9).scl(0.65, 1.15).scl(0.8, 0.95).scl(0.95, 1.4).scl(1.05, 2.2).scl(1.12, 0)
    core.rot(0, (0, 0, 0)).rot(1.1, (180, 360, 0))
    for k in range(3):  # кольца-орбиты вокруг ядра
        rg = ring(m, [0, 16, 0], 8 + k * 1.5, 16, GLOW("#B8F6FF", 0.8), size=(1.6, 0.4, 0.4), name=f"orbit{k}")
        rg.appear(0.1 + k * 0.08, 0.4 + k * 0.08).rot(0, (k * 60, 0, k * 35)).rot(1.0, (k * 60, 540, k * 35))
        rg.scl(0.95, 1).scl(1.1, 2.2).scl(1.15, 0)
    spikes = m.bone("spikes", [0, 16, 0])
    for i in range(16):
        a = math.tau * i / 16
        spikes.box([math.cos(a) * 9, 16 + math.sin(a) * 9, 0], [10, 0.8, 0.8], GLOW("#B8F6FF", 0.9), rot=[0, 0, math.degrees(a)])
    spikes.scl(0, 0, "step").scl(1.0, 0).scl(1.2, 2.4).scl(1.4, 0)
    spikes.rot(1.0, (0, 0, 0)).rot(1.4, (0, 90, 45))
    for k in range(3):
        shockwave(m, [0, 16, 0], GLOW(["#6BE8FF", "#B8F6FF", "#FFFFFF"][k], 0.8), 1.05 + k * 0.1, 1.9 + k * 0.1, 32, name=f"w{k}")
    burst(m, 30, [0, 16, 0], [GLOW("#6BE8FF", 0.9), ("plain", "#FFFFFF"), GLOW("#3FB8FF", 0.9)], speed=(18, 32), up=(-4, 10),
          size=(0.6, 1.4), t0=1.05, gravity=4, life=(0.7, 1.1), name="e")


@fx("light_absorption", 2.8)
def light_absorption(m):
    r = m.rng
    for i in range(18):  # лучи света стягиваются в точку
        a = math.tau * i / 18 + r.uniform(-0.1, 0.1)
        el = r.uniform(-0.5, 0.7)
        d = r.uniform(16, 24)
        dirv = (math.cos(a) * math.cos(el), math.sin(el), math.sin(a) * math.cos(el))
        c = [dirv[0] * d, 16 + dirv[1] * d, dirv[2] * d]
        b = m.bone(f"ray{i}", c)
        yaw = -math.degrees(math.atan2(dirv[2], dirv[0]))
        pitch = math.degrees(el)
        b.box(c, [9, 0.7, 0.7], GLOW("#FFF2B0", 0.85), rot=[0, yaw, pitch])
        t0 = r.uniform(0, 0.6)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.1, 1).scl(t0 + 0.9, (0.3, 1, 1)).scl(t0 + 1.0, 0)
        b.pos(t0, (0, 0, 0)).pos(t0 + 1.0, (-c[0], 16 - c[1], -c[2]), "catmullrom")
    core = m.bone("core", [0, 16, 0])
    blob(core, [0, 16, 0], 4, ("plain", "#050208"))
    blob(core, [0, 16, 0], 6, GLOW("#5A2A9E", 0.5))
    core.scl(0, 0).scl(1.6, 1.8, "catmullrom").scl(2.1, 2.3).scl(2.35, 2.6).scl(2.5, 0)
    core.rot(0, (0, 0, 0)).rot(2.5, (360, 720, 0))
    flash = m.bone("flash", [0, 16, 0])
    blob(flash, [0, 16, 0], 10, GLOW("#FFFFFF", 0.7))
    flash.life(2.4, 2.48, 2.52, 2.7)
    burst(m, 24, [0, 16, 0], [GLOW("#FFF2B0", 0.9), ("plain", "#FFFFFF")], speed=(16, 26), up=(-2, 4), size=(0.5, 1),
          t0=2.45, gravity=0, life=(0.3, 0.45), name="sp")


@fx("void_collapse", 2.8)
def void_collapse(m):
    sphere = m.bone("void", [0, 16, 0])
    blob(sphere, [0, 16, 0], 10, ("plain", "#050208"))
    blob(sphere, [0, 16, 0], 14, GLOW("#6A2CB0", 0.3))
    sphere.scl(0, 0).scl(0.6, 1.3, "catmullrom").scl(1.8, 1.4).scl(2.15, 0)
    sphere.rot(0, (0, 0, 0)).rot(2.2, (180, 540, 0))
    for k, (rad, col, sp) in enumerate(((11, "#B36BFF", 720), (14, "#7A30D0", -540), (17, "#4A1080", 400))):
        d = ring(m, [0, 16, 0], rad, 22 + k * 4, GLOW(col, 0.75), size=(3.2, 0.5, 2), name=f"disk{k}")
        d.scl(0, 0).scl(0.5 + k * 0.1, 1, "catmullrom").scl(1.8, 1).scl(2.15, 0)
        d.rot(0, (18, 0, 10)).rot(2.2, (18, sp, 10))
    r = m.rng
    for i in range(28):
        a = r.uniform(0, math.tau)
        d0 = r.uniform(16, 28)
        c = [math.cos(a) * d0, 16 + r.uniform(-9, 9), math.sin(a) * d0]
        b = m.bone(f"bit{i}", c)
        b.box(c, [1.4, 1.4, 1.4], r.choice([("glow", "#B36BFF", 0.9), ("plain", "#FFFFFF"), ("plain", "#6A2CB0")]))
        t0 = r.uniform(0.2, 1.1)
        b.life(t0, t0 + 0.1, t0 + 0.6, t0 + 0.7)
        # по спирали к центру
        for k in range(5):
            f = k / 4
            ang = f * 1.6
            nx = math.cos(a + ang) * d0 * (1 - f) - c[0]
            nz = math.sin(a + ang) * d0 * (1 - f) - c[2]
            b.pos(t0 + 0.7 * f, (nx, (16 - c[1]) * f, nz), "catmullrom")
    flash = m.bone("flash", [0, 16, 0])
    blob(flash, [0, 16, 0], 6, GLOW("#FFFFFF", 0.9))
    flash.life(2.12, 2.2, 2.25, 2.5).scl(2.25, 3)
    shockwave(m, [0, 16, 0], GLOW("#B36BFF", 0.8), 2.2, 2.7, 28)
    burst(m, 20, [0, 16, 0], [GLOW("#B36BFF", 0.9), ("plain", "#FFFFFF")], speed=(16, 26), up=(-4, 6), size=(0.6, 1.2),
          t0=2.2, gravity=0, life=(0.4, 0.6), name="out")


@fx("kfx_plasma_orb", 2.8)
def kfx_plasma_orb(m):
    r = m.rng
    orb = m.bone("orb", [0, 18, 0])
    blob(orb, [0, 18, 0], 4, ("orb", "#FFFFFF"))
    blob(orb, [0, 18, 0], 8, GLOW("#FF5BFF", 0.45))
    blob(orb, [0, 18, 0], 12, GLASS("#B33BFF", 0.22))
    orb.scl(0, 0).scl(0.5, 1.05, "catmullrom")
    for k in range(10):
        orb.scl(0.5 + k * 0.16, 1 + (0.1 if k % 2 else -0.04), "catmullrom")
    orb.scl(2.1, 1).scl(2.25, 1.9).scl(2.3, 0)
    orb.rot(0, (0, 0, 0)).rot(2.3, (360, 720, 0))
    for i in range(10):  # молнии от центра к стеклу шара
        arc = m.bone(f"arc{i}", [0, 18, 0])
        a = math.tau * i / 10
        el = r.uniform(-0.8, 0.8)
        prev = [0, 18, 0]
        for j in range(4):
            d = 1.5 + j * 1.3
            p = [math.cos(a) * math.cos(el) * d + r.uniform(-0.8, 0.8), 18 + math.sin(el) * d + r.uniform(-0.8, 0.8),
                 math.sin(a) * math.cos(el) * d + r.uniform(-0.8, 0.8)]
            mid = [(p[k] + prev[k]) / 2 for k in range(3)]
            ln = math.dist(p, prev)
            yaw = -math.degrees(math.atan2(p[2] - prev[2], p[0] - prev[0]))
            pitch = math.degrees(math.asin(max(-1, min(1, (p[1] - prev[1]) / max(ln, 1e-3)))))
            arc.box(mid, [ln + 0.3, 0.35, 0.35], GLOW("#FBE0FF", 0.95), rot=[0, yaw, pitch])
            prev = p
        t0 = 0.5 + r.uniform(0, 0.3)
        for k in range(9):
            arc.scl(t0 + k * 0.16, 1 if (k + i) % 2 else 0, "step")
        arc.rot(0, (0, 0, 0)).rot(2.2, (0, 220 * (1 if i % 2 else -1), 0))
        arc.scl(2.2, 0, "step")
    base = m.bone("stand", [0, 0, 0])
    base.box([0, 1.5, 0], [8, 3, 8], ("metal", "#2A2A33"))
    base.box([0, 4, 0], [4, 2, 4], ("metal", "#3A3A46"))
    base.appear(0, 0.3).scl(2.3, 1).scl(2.5, 0)
    for k in range(2):
        shockwave(m, [0, 18, 0], GLOW(["#FF5BFF", "#FFFFFF"][k], 0.85), 2.25 + k * 0.08, 2.75, 30, name=f"w{k}")
    burst(m, 28, [0, 18, 0], [GLOW("#FF5BFF", 0.9), ("plain", "#FFFFFF"), GLOW("#B33BFF", 0.9)], speed=(16, 28), up=(-4, 8),
          size=(0.6, 1.2), t0=2.25, gravity=4, life=(0.4, 0.55), name="sp")


@fx("kfx_pure_form", 3.0)
def kfx_pure_form(m):
    pillar = m.bone("pillar", [0, 0, 0])
    pillar.box([0, 32, 0], [7, 64, 7], ("glow", "#FFFFFF", 0.55))
    pillar.box([0, 32, 0], [13, 64, 13], ("glow", "#DFF4FF", 0.18))
    pillar.scl(0, (0, 1, 0)).scl(0.3, (1.1, 1, 1.1), "catmullrom").scl(0.4, 1).scl(2.4, 1).scl(3.0, (0, 1, 0))
    gem = m.bone("gem", [0, 20, 0])
    gem.box([0, 20, 0], [6, 6, 6], ("gem", "#BFEFFF", 0.85), rot=[45, 0, 45])
    gem.box([0, 20, 0], [3.5, 11, 3.5], ("gem", "#8FD8F5", 0.85), rot=[0, 45, 0])
    blob(gem, [0, 20, 0], 10, GLOW("#FFFFFF", 0.2))
    gem.scl(0, 0, "step").scl(0.4, 0).scl(0.75, 1.3, "catmullrom").scl(0.9, 1.15).scl(2.5, 1.15).scl(3.0, 0)
    gem.rot(0.4, (0, 0, 0)).rot(3.0, (0, 720, 0))
    gem.pos(0.8, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom")
    for k in range(3):
        rg = ring(m, [0, 20, 0], 8 + k * 3, 14, GLOW("#FFFFFF", 0.9), size=(1, 1, 1), name=f"orbit{k}")
        rg.rot(0, (k * 40, 0, k * 25)).rot(3.0, (k * 40, 360 * (1 if k % 2 else -1), k * 25))
        rg.appear(0.5 + k * 0.1, 0.9 + k * 0.1).pos(0.8, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    ground = ring(m, [0, 0.3, 0], 9, 20, GLOW("#FFFFFF", 0.7), size=(2.6, 0.3, 1), name="sigil")
    ground.appear(0.1, 0.4).rot(0, (0, 0, 0)).rot(3.0, (0, -180, 0)).scl(2.6, 1).scl(3.0, 0)
    rise(m, 30, 7, [GLOW("#FFFFFF", 0.8), GLOW("#CFF3FF", 0.8)], height=(24, 46), size=(0.5, 1.1), t0=0.3, life=(1.2, 2.0), name="spark")


@fx("angelic_bless", 3.0)
def angelic_bless(m):
    beam = m.bone("beam", [0, 0, 0])
    beam.box([0, 32, 0], [6, 64, 6], ("glow", "#FFFFFF", 0.5))
    beam.box([0, 32, 0], [13, 64, 13], ("glow", "#FFF0B0", 0.16))
    beam.scl(0, (0, 1, 0)).scl(0.4, (1.1, 1, 1.1), "catmullrom").scl(0.5, 1).scl(2.5, 1).scl(3.0, (0, 1, 0))
    halo_r = ring(m, [0, 38, 0], 4.5, 18, ("brass", "#FFD93B"), size=(1.8, 0.7, 0.9), name="halo")
    halo_r.appear(0.3, 0.7).pos(0.3, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    halo_r.rot(0, (0, 0, 0)).rot(3.0, (0, 360, 0))
    soul = humanoid(m.root, ("glow", "#FFF7E0", 0.6), ("glow", "#FFFFFF", 0.65), name="soul", face="facehollow")
    soul.scl(0, 0, "step").scl(0.4, 0).scl(0.8, 1).scl(2.6, 1).scl(3.0, 0)
    soul.pos(0.6, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom")
    wings = m.bone("wings", [0, 22, 3])
    for s in (-1, 1):
        w = wings.bone(f"wing{s}", [s * 2, 24, 3])
        for j in range(6):  # перья ярусами
            for row in range(2):
                ln = 12 - j * 1.4 - row * 3
                w.box([s * (4 + j * 2.4), 25 - j * 1.4 - row * 2, 4 + row * 0.4], [2.6, ln, 0.8],
                      ("paper", "#FFFFFF" if (j + row) % 2 else "#EEF3FF"))
        for t, a in ((0.5, 0), (0.9, 30), (1.3, -5), (1.7, 30), (2.1, -5), (2.5, 25), (2.9, 0)):
            w.rot(t, (0, s * 10, s * a), "catmullrom")
    wings.appear(0.4, 0.8).pos(0.8, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    rise(m, 28, 8, [GLOW("#FFFFFF", 0.85), GLOW("#FFF2B0", 0.85), ("plain", "#FFE680")], height=(20, 42), size=(0.5, 1.1),
         t0=0.3, life=(1.2, 2.0), name="spark")


@fx("water_evaporation", 3.0)
def water_evaporation(m):
    puddle = m.bone("puddle", [0, 0, 0])
    for i in range(12):
        a = math.tau * i / 12
        puddle.box([math.cos(a) * 6, 0.3, math.sin(a) * 6], [7, 0.5, 7], ("liquid", "#3E8EE0", 0.85))
    puddle.box([0, 0.4, 0], [11, 0.55, 11], ("liquid", "#5BA8F2", 0.85))
    puddle.box([2, 0.7, -2], [3, 0.2, 2], ("plain", "#E0F2FF"))
    puddle.scl(0, (0, 1, 0)).scl(0.5, (1.1, 1, 1.1), "catmullrom").scl(0.65, 1).scl(2.6, (0.1, 1, 0.1)).scl(2.8, 0)
    body = humanoid(m.root, ("liquid", "#4FA3F0", 0.75), ("liquid", "#7EC0F7", 0.75), face="facehollow")
    body.scl(0, 1).scl(0.6, (1.1, 0.6, 1.1), "catmullrom").scl(0.9, (1.4, 0.02, 1.4)).scl(0.95, 0)
    burst(m, 16, [0, 14, 0], [("liquid", "#3E8EE0", 0.85), ("liquid", "#5BA8F2", 0.85)], speed=(2, 7), up=(0, 4), size=(1, 2),
          t0=0.4, life=(0.6, 0.8), gravity=40, name="drop")
    rise(m, 36, 9, [GLOW("#FFFFFF", 0.55), GLOW("#E6F2FF", 0.5), GLOW("#CFE4F7", 0.5)], height=(16, 36), size=(2, 4.5),
         t0=0.7, life=(1.2, 2.0), y0=(0.5, 3), name="steam", spin=60)


@fx("feather_scatter", 3.0)
def feather_scatter(m):
    r = m.rng
    cols = ["#FFFFFF", "#F2F2F2", "#E6E6E6", "#FFF8EE"]
    poof = m.bone("poof", [0, 16, 0])
    blob(poof, [0, 16, 0], 12, GLOW("#FFFFFF", 0.6))
    poof.scl(0, 0).scl(0.12, 1.4).scl(0.35, 0)
    for i in range(28):
        c = [0, 16, 0]
        b = m.bone(f"f{i}", c)
        col = ("paper", r.choice(cols))
        b.box([0, 16, 0], [0.4, 0.4, 7], ("plain", "#D8D2C8"))  # стержень
        b.box([0.9, 16, 0.6], [1.6, 0.2, 5.4], col)  # опахало
        b.box([-0.8, 16, 0.8], [1.3, 0.2, 4.6], col)
        a = r.uniform(0, math.tau)
        v = r.uniform(8, 18)
        t0 = r.uniform(0, 0.12)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.05, 1)
        for k in range(10):
            tt = k * 0.3
            out = v * (1 - math.exp(-tt * 3))
            y = 12 * (1 - math.exp(-tt * 4)) - 5.5 * tt
            sway = math.sin(tt * 4 + i) * 2.5
            b.pos(t0 + tt, (math.cos(a) * out + sway, max(-15.5, y), math.sin(a) * out + math.cos(tt * 4 + i)), "catmullrom")
            b.rot(t0 + tt, (math.sin(k + i) * 40, k * 45 + i * 20, math.cos(k * 1.3 + i) * 40), "catmullrom")
        b.scl(2.6, 1).scl(3.0, 0)
