"""40 эффектов убийства для вкладки New Anims. Каждый - функция (Model) -> None."""
import math
from bblib import Model, burst, rise, ring, shockwave, humanoid, text

EFFECTS = {}


def fx(id, length):
    def wrap(f):
        EFFECTS[id] = (f, length)
        return f
    return wrap


# ======================================================================
@fx("shark_attack", 3.0)
def shark_attack(m):
    water = [("liquid", "#2F7FD6"), ("liquid", "#4FA3F0"), ("liquid", "#9BD3FF"), "#FFFFFF"]
    pool = ring(m, [0, 0.3, 0], 10, 22, ("liquid", "#2C6FC2"), size=(4, 0.4, 3), name="pool")
    pool.appear(0, 0.3).scl(2.5, 1).scl(3.0, 0)
    sh = m.bone("shark", [0, 0, 0])
    body = sh.bone("body", [0, 8, 0])
    gray, light, dark = ("skin", "#7C8A96"), ("skin", "#D9E1E6"), ("skin", "#56636E")
    body.box([0, 12, 2], [10, 10, 18], gray)
    body.box([0, 8, 2], [9, 3, 16], light)
    body.box([0, 22, 4], [2, 8, 5], dark, rot=[-20, 0, 0])  # плавник
    tail = body.bone("tail", [0, 12, 11])
    tail.box([0, 12, 15], [6, 7, 8], gray)
    tail.box([0, 16, 20], [1.5, 9, 4], dark, rot=[30, 0, 0])
    tail.box([0, 8, 20], [1.5, 7, 4], dark, rot=[-30, 0, 0])
    head = body.bone("head", [0, 12, -7])
    head.box([0, 15, -11], [9, 6, 9], gray)
    for i in range(4):
        head.box([-3 + i * 2, 12, -15], [1, 2, 1], "#FFFFFF")
    head.box([-4.6, 16, -12], [0.4, 1.4, 1.4], "#111111")
    head.box([4.6, 16, -12], [0.4, 1.4, 1.4], "#111111")
    jaw = body.bone("jaw", [0, 10, -7])
    jaw.box([0, 9, -11], [8, 3, 8], light)
    for i in range(4):
        jaw.box([-3 + i * 2, 11, -14.5], [1, 2, 1], "#FFFFFF")
    # выныривает, кусает, уходит под воду
    sh.pos(0, (0, -34, 0)).pos(0.5, (0, -6, 0), "catmullrom").pos(0.8, (0, 6, 0), "catmullrom") \
        .pos(1.6, (0, 2, 0), "catmullrom").pos(2.3, (0, -40, 0), "catmullrom")
    sh.rot(0, (60, 0, 0)).rot(0.7, (10, 0, 0), "catmullrom").rot(1.6, (-10, 0, 0)).rot(2.3, (-70, 0, 0), "catmullrom")
    head.rot(0.4, (0, 0, 0)).rot(0.7, (-25, 0, 0)).rot(1.0, (0, 0, 0)).rot(1.15, (-20, 0, 0)).rot(1.3, (0, 0, 0))
    jaw.rot(0.4, (0, 0, 0)).rot(0.7, (30, 0, 0)).rot(1.0, (0, 0, 0)).rot(1.15, (25, 0, 0)).rot(1.3, (0, 0, 0))
    tail.rot(0, (0, 25, 0)).rot(0.4, (0, -25, 0)).rot(0.8, (0, 25, 0)).rot(1.2, (0, -25, 0)).rot(1.6, (0, 25, 0)).rot(2.0, (0, -25, 0))
    sh.scl(2.4, 1).scl(2.5, 0)
    burst(m, 18, [0, 2, 0], water, speed=(8, 18), up=(18, 30), t0=0.45, life=(0.8, 1.2), name="sp")
    burst(m, 14, [0, 2, 0], water, speed=(8, 16), up=(16, 26), t0=2.0, life=(0.6, 0.9), name="sp2")


@fx("ice_shatter", 2.6)
def ice_shatter(m):
    ice = [("ice", c) for c in ("#BFEFFF", "#8FD8F5", "#E8FBFF", "#6FC2E8")]
    blk = m.bone("ice", [0, 16, 0])
    for i in range(10):
        a = math.tau * i / 10
        blk.box([math.cos(a) * 5, 16, math.sin(a) * 5], [5, 34, 5], ice[i % 4], rot=[0, -math.degrees(a), 0])
    blk.box([0, 34, 0], [12, 3, 12], ("ice", "#E8FBFF"))
    blk.scl(0, (1, 0, 1)).scl(0.5, 1, "catmullrom").scl(1.1, 1).scl(1.12, 0)
    blk.rot(0.6, (0, 0, 0)).rot(0.7, (0, 0, 3)).rot(0.8, (0, 0, -3)).rot(0.9, (0, 0, 2)).rot(1.0, (0, 0, 0))
    burst(m, 34, [0, 16, 0], ice, speed=(12, 26), up=(8, 22), size=(1.5, 4), t0=1.1, life=(1.0, 1.4), name="sh")
    rise(m, 14, 10, ["#FFFFFF", "#E8FBFF"], height=(6, 14), size=(0.5, 1), t0=1.2, life=(0.8, 1.2), name="fr")


@fx("glass_shatter", 2.4)
def glass_shatter(m):
    glass = [("glass", c) for c in ("#D8F2FF", "#B8E4F7", "#EEF9FF", "#9AD0EA")]
    r = m.rng
    for gx in range(4):
        for gy in range(6):
            c = [-7.5 + gx * 5, 3 + gy * 5.5, -6]
            b = m.bone(f"pane{gx}_{gy}", c)
            b.box(c, [4.8, 5.3, 0.5], glass[(gx + gy) % 4])
            t0 = 0.6 + r.uniform(0, 0.25)
            b.appear(0, 0.25)
            b.rot(0.45, (0, 0, 0)).rot(0.5, (0, 0, r.uniform(-4, 4)))  # трещина
            L = r.uniform(1.0, 1.4)
            dx, dz = r.uniform(-6, 6), r.uniform(-10, -2)
            for k in range(6):
                tt = L * k / 5
                b.pos(t0 + tt, (dx * tt, max(-c[1] + 1, -24 * tt * tt), dz * tt), "catmullrom")
            b.rot(t0 + L, (r.uniform(-200, 200), r.uniform(-200, 200), r.uniform(-90, 90)))
            b.scl(t0 + L * 0.8, 1).scl(t0 + L, 0)
    crack = m.bone("crack", [0, 16, -6.5])
    for i in range(7):
        a = math.tau * i / 7
        crack.box([math.cos(a) * 5, 16 + math.sin(a) * 5, -6.6], [10, 0.4, 0.2], "#FFFFFF", rot=[0, 0, math.degrees(a)])
    crack.life(0.4, 0.45, 0.6, 0.62)
    burst(m, 20, [0, 16, -6], ["#FFFFFF", "#D8F2FF"], speed=(10, 20), up=(4, 12), size=(0.6, 1.2), t0=0.6, name="sp")


@fx("rust_decay", 3.0)
def rust_decay(m):
    rust = [("rock", c) for c in ("#8B4A22", "#B5652B", "#6B3A1E", "#C98244", "#4E2C18")]
    r = m.rng
    body = humanoid(m.root, ("metal", "#8E99A3"), ("metal", "#A7B1BA"), face="face")
    body.scl(0, 1).scl(1.6, (1, 0.9, 1)).scl(2.0, (0.9, 0.05, 0.9)).scl(2.05, 0)
    for i in range(26):  # пятна ржавчины проступают на силуэте
        c = [r.uniform(-7, 7), r.uniform(2, 31), -2.4 - r.uniform(0, 0.4)]
        b = body.bone(f"spot{i}", c)
        b.box(c, [r.uniform(1.5, 3), r.uniform(1.5, 3), 0.6], r.choice(rust))
        b.appear(r.uniform(0.1, 1.2), 1.5)
    burst(m, 30, [0, 14, 0], rust, speed=(3, 9), up=(0, 6), size=(1, 2.6), t0=1.6, life=(1.0, 1.3), gravity=24, name="fl", flat=True)
    rise(m, 16, 6, rust, height=(4, 10), size=(0.6, 1.4), t0=0.6, life=(1.0, 1.6), name="dust")
    pile = m.bone("pile", [0, 0, 0])
    for i in range(9):
        a = math.tau * i / 9
        pile.box([math.cos(a) * 4, 1, math.sin(a) * 4], [5, 2, 5], rust[i % 5])
    pile.box([0, 2.5, 0], [6, 3, 6], rust[1])
    pile.appear(1.8, 2.2).scl(2.6, 1).scl(3.0, 0)


@fx("quicksand", 3.2)
def quicksand(m):
    sand = [("stone", c) for c in ("#D9B86C", "#C9A458", "#E8CD8A", "#B48E44")]
    for k in range(3):
        rg = ring(m, [0, 0.2 + k * 0.1, 0], 5 + k * 4, 14 + k * 6, sand[k], size=(3, 0.4, 2.5), name=f"swirl{k}")
        rg.appear(0, 0.4).scl(2.8, 1).scl(3.2, 0)
        rg.rot(0, (0, 0, 0)).rot(3.2, (0, (720 - k * 180) * (1 if k % 2 == 0 else -1), 0))
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55")
    body.pos(0.3, (0, 0, 0)).pos(2.4, (0, -34, 0), "catmullrom")
    body.rot(0.3, (0, 0, 0)).rot(1.0, (0, 0, 6)).rot(1.6, (0, 0, -6)).rot(2.4, (0, 0, 0))
    body.scl(2.4, 1).scl(2.45, 0)
    arm = m.bone("hand", [0, 0, 0])
    arm.box([0, 3, 0], [2, 6, 2], "#C9A88A")
    arm.life(2.2, 2.3, 2.7, 2.9)
    arm.pos(2.2, (0, -4, 0)).pos(2.5, (0, 0, 0)).pos(2.9, (0, -6, 0))
    rise(m, 18, 10, sand, height=(3, 8), size=(0.6, 1.4), t0=0.2, life=(0.8, 1.4), y0=(0.5, 2), name="gr")


@fx("knockout_ko", 2.6)
def knockout_ko(m):
    stars = m.bone("stars", [0, 34, 0])
    for i in range(5):
        a = math.tau * i / 5
        c = [math.cos(a) * 7, 34, math.sin(a) * 7]
        s = stars.bone(f"star{i}", c)
        s.box(c, [3, 1, 1], "#FFD93B")
        s.box(c, [1, 3, 1], "#FFD93B")
        s.box(c, [1, 1, 3], "#FFF4B0")
        s.rot(0, (0, 0, 0)).rot(2.6, (360, 360, 0))
    stars.appear(0, 0.3).rot(0, (0, 0, 0)).rot(2.6, (0, 720, 0)).scl(2.2, 1).scl(2.5, 0)
    ko = text(m.root, "KO!", [0, 44, -2], 2.2, "#FF3B3B", name="ko", depth=2)
    shadow = text(m.root, "KO!", [0.6, 43.4, -0.6], 2.2, "#7A1010", name="kos", depth=1.5)
    for b in (ko, shadow):
        b.scl(0, 0, "step").scl(0.35, 0).scl(0.55, 1.4).scl(0.7, 1).scl(2.2, 1).scl(2.45, 0)
        b.rot(0.35, (0, 0, -20)).rot(0.6, (0, 0, 8)).rot(0.8, (0, 0, 0))
    burst(m, 16, [0, 40, -2], ["#FFD93B", "#FFFFFF", "#FF8A3B"], speed=(10, 18), up=(6, 14), size=(0.8, 1.6), t0=0.4, name="pop")
    shockwave(m, [0, 1, 0], "#FFD93B", 0.1, 0.6, 20)


@fx("bubble_burst", 2.8)
def bubble_burst(m):
    r = m.rng
    cols = ["#9EE3FF", "#C8F1FF", "#7ED0F5", "#E6FAFF"]
    for i in range(16):
        c = [r.uniform(-8, 8), r.uniform(2, 20), r.uniform(-8, 8)]
        s = r.uniform(2, 5)
        b = m.bone(f"bub{i}", c)
        b.box(c, [s, s, s], r.choice(cols))
        b.box([c[0] - s * 0.25, c[1] + s * 0.25, c[2] - s * 0.5], [s * 0.3, s * 0.3, 0.2], "#FFFFFF")
        t0 = r.uniform(0, 0.8)
        pop = t0 + r.uniform(1.0, 1.7)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.3, 1, "catmullrom").scl(pop - 0.08, 1.25).scl(pop, 0)
        b.pos(t0, (0, 0, 0)).pos(pop, (r.uniform(-3, 3), r.uniform(10, 22), r.uniform(-3, 3)), "catmullrom")
        burst(m, 5, [c[0], c[1] + 14, c[2]], cols, speed=(6, 10), up=(2, 6), size=(0.4, 0.8), t0=pop - 0.05,
              life=(0.3, 0.5), gravity=10, name=f"d{i}_")


@fx("spectral_fade", 3.0)
def spectral_fade(m):
    ghost = humanoid(m.root, ("glow", "#CFE9FF"), "#EAF6FF", name="ghost", face="facehollow")
    ghost.scl(0, 0, "step").scl(0.1, 0).scl(0.5, 1).scl(2.0, 1).scl(2.8, (0.2, 1.6, 0.2))
    ghost.pos(0.3, (0, 0, 0)).pos(2.8, (0, 40, 0), "catmullrom")
    ghost.rot(0.3, (0, 0, 0)).rot(1.2, (0, 0, 5)).rot(2.0, (0, 0, -5)).rot(2.8, (0, 0, 0))
    rise(m, 26, 8, ["#CFE9FF", "#9EC9F0", "#FFFFFF"], height=(20, 40), size=(0.5, 1.2), t0=0.3, life=(1.2, 2.0), name="w")


@fx("energy_dissipation", 2.4)
def energy_dissipation(m):
    core = m.bone("core", [0, 16, 0])
    core.box([0, 16, 0], [6, 6, 6], "#FFFFFF")
    core.box([0, 16, 0], [8, 8, 8], ("orb", "#6BE8FF"), rot=[45, 45, 0])
    core.scl(0, 0).scl(0.4, 1.3, "catmullrom").scl(0.8, 1).scl(1.0, 2).scl(1.1, 0)
    core.rot(0, (0, 0, 0)).rot(1.1, (180, 360, 0))
    spikes = m.bone("spikes", [0, 16, 0])
    for i in range(12):
        a = math.tau * i / 12
        spikes.box([math.cos(a) * 8, 16 + math.sin(a) * 8, 0], [8, 1, 1], "#B8F6FF", rot=[0, 0, math.degrees(a)])
    spikes.scl(0, 0, "step").scl(0.9, 0).scl(1.2, 2.2).scl(1.4, 0)
    spikes.rot(0.9, (0, 0, 0)).rot(1.4, (0, 90, 45))
    for k in range(3):
        shockwave(m, [0, 16, 0], ["#6BE8FF", "#B8F6FF", "#FFFFFF"][k], 1.0 + k * 0.12, 1.8 + k * 0.12, 30, name=f"w{k}")
    burst(m, 26, [0, 16, 0], ["#6BE8FF", "#FFFFFF", "#3FB8FF"], speed=(18, 30), up=(-4, 10), size=(0.6, 1.4),
          t0=1.05, gravity=4, life=(0.7, 1.1), name="e")


@fx("stone_crumble", 2.6)
def stone_crumble(m):
    stone = [("stone", c) for c in ("#8A8A8A", "#9C9C9C", "#6F6F6F", "#B0B0B0", "#7D7D7D")]
    r = m.rng
    idx = 0
    for gy in range(8):
        for gx in range(2):
            for gz in range(2):
                c = [-2.25 + gx * 4.5, 2 + gy * 4, -2.25 + gz * 4.5]
                b = m.bone(f"s{idx}", c)
                idx += 1
                b.box(c, [4.4, 3.9, 4.4], r.choice(stone))
                b.appear(0, 0.3)
                t0 = 0.6 + (7 - gy) * 0.06 + r.uniform(0, 0.1)
                L = r.uniform(0.9, 1.3)
                a = r.uniform(0, math.tau)
                v = r.uniform(4, 12)
                for k in range(7):
                    tt = L * k / 6
                    y = max(-c[1] + 2, 6 * tt - 0.5 * 40 * tt * tt)
                    b.pos(t0 + tt, (math.cos(a) * v * tt, y, math.sin(a) * v * tt), "catmullrom")
                b.rot(t0, (0, 0, 0)).rot(t0 + L, (r.uniform(-120, 120), r.uniform(-90, 90), r.uniform(-120, 120)))
                b.scl(2.2, 1).scl(2.6, 0)
    rise(m, 18, 10, ["#BDBDBD", "#A0A0A0"], height=(4, 10), size=(0.8, 2), t0=0.8, life=(0.9, 1.4), y0=(0.5, 4), name="dust")


@fx("sand_dissolve", 2.8)
def sand_dissolve(m):
    sand = [("stone", c) for c in ("#E3C27A", "#D2AE62", "#F0D79C", "#C39A4D")]
    r = m.rng
    idx = 0
    for gy in range(11):
        for gx in range(-2, 3):
            if gy > 8 and abs(gx) > 1:
                continue
            c = [gx * 3, 1.5 + gy * 3, 0]
            b = m.bone(f"g{idx}", c)
            idx += 1
            b.box(c, [2.8, 2.8, 2.8], r.choice(sand))
            t0 = 0.4 + (10 - gy) * 0.09 + r.uniform(0, 0.15)
            L = r.uniform(0.9, 1.3)
            b.pos(t0, (0, 0, 0)).pos(t0 + L, (r.uniform(14, 26), r.uniform(-4, 8), r.uniform(-6, 6)), "catmullrom")
            b.rot(t0, (0, 0, 0)).rot(t0 + L, (r.uniform(-180, 180), r.uniform(-180, 180), 0))
            b.scl(t0 + L * 0.5, 1).scl(t0 + L, 0)
    rise(m, 16, 6, sand, height=(4, 12), size=(0.4, 0.9), t0=0.5, life=(1.0, 1.6), drift=12, name="gr")


@fx("water_evaporation", 3.0)
def water_evaporation(m):
    puddle = m.bone("puddle", [0, 0, 0])
    for i in range(10):
        a = math.tau * i / 10
        puddle.box([math.cos(a) * 6, 0.3, math.sin(a) * 6], [7, 0.5, 7], ("liquid", "#3E8EE0"))
    puddle.box([0, 0.4, 0], [10, 0.5, 10], ("liquid", "#5BA8F2"))
    puddle.box([2, 0.6, -2], [3, 0.2, 2], "#BFE3FF")
    puddle.scl(0, (0, 1, 0)).scl(0.5, 1, "catmullrom").scl(2.6, (0.1, 1, 0.1)).scl(2.8, 0)
    burst(m, 14, [0, 14, 0], ["#3E8EE0", "#5BA8F2"], speed=(2, 6), up=(0, 4), size=(1, 2), t0=0.0, life=(0.6, 0.8), gravity=40, name="drop")
    rise(m, 34, 9, ["#FFFFFF", "#E6F2FF", "#CFE4F7"], height=(16, 34), size=(1.5, 3.5), t0=0.6, life=(1.2, 2.0), y0=(0.5, 3), name="steam", spin=60)


@fx("sound_wave_disperse", 2.4)
def sound_wave_disperse(m):
    cols = ["#B36BFF", "#7F5BFF", "#E3B8FF", "#5B8CFF"]
    for k in range(6):
        b = m.bone(f"wave{k}", [0, 16, 0])
        n = 18
        for i in range(n):
            a = math.tau * i / n
            b.box([math.cos(a) * 4, 16 + math.sin(a) * 4, 0], [2, 0.8, 1.2], cols[k % 4], rot=[0, 0, math.degrees(a) + 90])
        t0 = k * 0.25
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.02, 1).scl(t0 + 1.0, 6).scl(t0 + 1.02, 0)
        b.rot(0, (0, 0, 0)).rot(2.4, (0, 90 * (k % 2 * 2 - 1), 0))
    bars = m.bone("eq", [0, 0, 0])
    r = m.rng
    for i in range(7):
        c = [-9 + i * 3, 0, -8]
        bb = bars.bone(f"bar{i}", c)
        bb.box([c[0], 4, c[2]], [2, 8, 2], cols[i % 4])
        for k in range(10):
            bb.scl(k * 0.22, (1, r.uniform(0.2, 1.6), 1))
    bars.appear(0, 0.2).scl(2.1, 1).scl(2.4, 0)


@fx("digital_disintegration", 2.6)
def digital_disintegration(m):
    cols = [("digital", c) for c in ("#00FF88", "#00D4FF", "#B6FFDA", "#0A7A4A")]
    r = m.rng
    idx = 0
    for gy in range(10):
        for gx in range(-2, 3):
            if gy > 7 and abs(gx) > 1:
                continue
            c = [gx * 3.2, 1.6 + gy * 3.2, 0]
            b = m.bone(f"px{idx}", c)
            idx += 1
            b.box(c, [3, 3, 3], r.choice(cols))
            t0 = 0.3 + gy * 0.12 + r.uniform(0, 0.2)
            # "глитч": скачки на шаговой интерполяции, потом улетает вверх
            b.pos(0, (0, 0, 0), "step").pos(t0, (r.choice([-2, 2]), 0, 0), "step").pos(t0 + 0.1, (0, 0, 0))
            b.pos(t0 + 0.2, (0, 0, 0)).pos(t0 + 1.0, (r.uniform(-4, 4), r.uniform(20, 34), r.uniform(-4, 4)), "catmullrom")
            b.scl(t0 + 0.6, 1).scl(t0 + 1.0, 0, "step")
            b.rot(t0 + 0.2, (0, 0, 0)).rot(t0 + 1.0, (0, r.choice([90, -90]), 0), "step")
    scan = m.bone("scan", [0, 0, 0])
    scan.box([0, 0.5, 0], [18, 0.6, 18], "#00FF88")
    scan.pos(0.2, (0, 0, 0)).pos(1.8, (0, 36, 0)).life(0.1, 0.2, 1.8, 1.9)


@fx("tentacle_grasp", 3.2)
def tentacle_grasp(m):
    cols = [("skin", c) for c in ("#5B2A86", "#7B3FB0", "#3D1C5E")]
    hole = ring(m, [0, 0.3, 0], 9, 20, "#14081E", size=(4, 0.5, 4), name="hole")
    hole.box([0, 0.25, 0], [14, 0.4, 14], "#0B0410")
    hole.appear(0, 0.3).scl(2.9, 1).scl(3.2, 0)
    for k in range(5):
        a = math.tau * k / 5
        base = [math.cos(a) * 8, 0, math.sin(a) * 8]
        parent = m.bone(f"t{k}", base)
        parent.rot(0, (0, 180 - math.degrees(a), 0))
        seg = parent
        for j in range(6):
            y = j * 5
            s = seg.bone(f"t{k}_{j}", [base[0], y, base[2]])
            w = 3.2 - j * 0.4
            s.box([base[0], y + 2.5, base[2]], [w, 5.2, w], cols[j % 3])
            if j % 2 == 0:
                s.box([base[0] + w * 0.55, y + 2.5, base[2]], [0.5, 1.2, 1.2], "#E7B7FF")
            # изгибается к центру, обхватывает, отпускает
            s.rot(0, (0, 0, 0)).rot(0.6, (0, 0, -(3 + j * 1.5)), "catmullrom").rot(1.2, (0, 0, -(6 + j * 3)), "catmullrom") \
                .rot(2.0, (0, 0, -(8 + j * 3.5))).rot(2.6, (0, 0, 5))
            seg = s
        parent.scl(0, (1, 0, 1)).scl(0.6, 1, "catmullrom").scl(2.4, 1).scl(3.0, (1, 0, 1))
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55")
    body.pos(1.4, (0, 0, 0)).pos(2.6, (0, -34, 0), "catmullrom").scl(2.6, 1).scl(2.62, 0)


@fx("plantfood_feasting", 3.0)
def plantfood_feasting(m):
    green, dgreen, red, white = ("leaf", "#3FA34D"), ("leaf", "#2A7A36"), ("skin", "#D23A3A"), "#FFFFFF"
    plant = m.bone("plant", [0, 0, 0])
    for j in range(5):
        plant.box([0, 2 + j * 4, 0], [2.4, 4.2, 2.4], green if j % 2 else dgreen)
    for s in (-1, 1):
        plant.box([s * 4, 2, 0], [6, 0.8, 3], green, rot=[0, 0, s * 20])
    head = plant.bone("head", [0, 22, 0])
    top = head.bone("top", [0, 22, 3])
    top.box([0, 25, -2], [12, 5, 12], red)
    for i in range(4):
        top.box([-4.5 + i * 3, 22, -7.5], [1, 2, 1], white)
        top.box([-3 + i * 2, 27.6, -3 + (i % 2) * 3], [1.5, 0.6, 1.5], white)
    bot = head.bone("bot", [0, 22, 3])
    bot.box([0, 19.5, -2], [12, 5, 12], red)
    for i in range(4):
        bot.box([-4.5 + i * 3, 22, -7.5], [1, 2, 1], white)
    plant.scl(0, (1, 0, 1)).scl(0.5, 1, "catmullrom").scl(2.6, 1).scl(3.0, (1, 0, 1))
    head.rot(0, (0, 0, 0)).rot(0.7, (25, 0, 0)).rot(1.0, (0, 0, 0)).rot(1.3, (15, 0, 0)).rot(1.6, (0, 0, 0))
    for t in (0.5, 1.1, 1.7, 2.2):
        top.rot(t, (-40, 0, 0)).rot(t + 0.18, (0, 0, 0))
        bot.rot(t, (30, 0, 0)).rot(t + 0.18, (0, 0, 0))
    burst(m, 18, [0, 24, -6], ["#9EEA6A", "#FFFFFF", "#D23A3A"], speed=(8, 14), up=(6, 14), size=(0.6, 1.4), t0=0.7, name="crumb")


@fx("tertis_smash", 3.0)
def tertis_smash(m):
    shapes = [("#00E5FF", [(0, 0), (1, 0), (2, 0), (3, 0)]), ("#FFE500", [(0, 0), (1, 0), (0, 1), (1, 1)]),
              ("#B000FF", [(0, 0), (1, 0), (2, 0), (1, 1)]), ("#00E040", [(1, 0), (2, 0), (0, 1), (1, 1)]),
              ("#FF2A2A", [(0, 0), (1, 0), (1, 1), (2, 1)]), ("#FF8A00", [(0, 0), (1, 0), (2, 0), (2, 1)])]
    px = 4
    placements = [(0, -8, 0), (1, 4, 0), (2, -4, 4), (3, 2, 4), (4, -8, 8), (5, 2, 8)]
    for n, (si, x0, y0) in enumerate(placements):
        col, cells = shapes[si]
        b = m.bone(f"piece{n}", [x0, y0 + 2, 0])
        for (cx, cy) in cells:
            c = [x0 + cx * px + 2, y0 + cy * px + 2, 0]
            b.box(c, [px * 0.96, px * 0.96, px * 0.96], col)
            b.box([c[0], c[1], c[2] - px * 0.49], [px * 0.6, px * 0.6, 0.2], "#FFFFFF")
        t0 = n * 0.28
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.01, 1)
        b.pos(t0, (0, 40, 0)).pos(t0 + 0.35, (0, 0, 0))
        b.rot(t0, (0, 0, 90)).rot(t0 + 0.2, (0, 0, 0), "step")
        b.scl(2.0, 1).scl(2.1, (1.2, 0.2, 1.2)).scl(2.2, 0)
    flash = m.bone("flash", [0, 6, 0])
    flash.box([0, 6, -3], [26, 8, 1], "#FFFFFF")
    flash.life(1.9, 2.0, 2.1, 2.2)
    burst(m, 24, [0, 6, 0], ["#00E5FF", "#FFE500", "#B000FF", "#00E040", "#FF2A2A"], speed=(10, 20), up=(10, 18),
          size=(1.2, 2.2), t0=2.1, life=(0.7, 0.9), name="bit")


@fx("light_absorption", 2.8)
def light_absorption(m):
    rays = m.bone("rays", [0, 16, 0])
    for i in range(14):
        a = math.tau * i / 14
        for j in range(3):
            d = 10 + j * 6
            rays.box([math.cos(a) * d, 16 + math.sin(a * 2) * 3 * j, math.sin(a) * d], [4, 0.8, 0.8], "#FFF2B0",
                     rot=[0, -math.degrees(a), 0])
    rays.scl(0, 1.6).scl(1.6, 0.05, "catmullrom").scl(1.7, 0)
    rays.rot(0, (0, 0, 0)).rot(1.7, (0, 360, 0))
    core = m.bone("core", [0, 16, 0])
    core.box([0, 16, 0], [4, 4, 4], "#000000")
    core.box([0, 16, 0], [5, 5, 5], "#1A0B2E", rot=[45, 45, 0])
    core.scl(0, 0).scl(1.6, 1.8, "catmullrom").scl(2.2, 2.2).scl(2.5, 0)
    core.rot(0, (0, 0, 0)).rot(2.5, (360, 720, 0))
    burst(m, 20, [0, 16, 0], ["#FFF2B0", "#FFFFFF"], speed=(16, 24), up=(-2, 4), size=(0.5, 1), t0=2.4, gravity=0, life=(0.4, 0.6), name="sp")


@fx("astral_projection", 3.0)
def astral_projection(m):
    soul = humanoid(m.root, ("glow", "#8A6BFF"), "#B8A6FF", name="soul", face="facehollow")
    soul.scl(0, 0, "step").scl(0.2, 0).scl(0.6, 1).scl(2.4, 1).scl(3.0, 0)
    soul.pos(0.2, (0, 0, 0)).pos(3.0, (0, 44, 0), "catmullrom")
    soul.rot(0.2, (0, 0, 0)).rot(3.0, (0, 360, 0), "catmullrom")
    cord = m.bone("cord", [0, 16, 0])
    for j in range(8):
        cord.box([math.sin(j) * 1.5, 16 + j * 4, 0], [0.8, 4, 0.8], "#D9CCFF")
    cord.scl(0, 0, "step").scl(0.5, (1, 0, 1)).scl(2.2, (1, 2.4, 1)).scl(2.5, 0)
    stars = ring(m, [0, 40, 0], 12, 10, "#FFFFFF", size=(1, 1, 1), name="stars")
    stars.appear(0.4, 0.8).rot(0, (0, 0, 0)).rot(3.0, (0, -540, 0)).scl(2.6, 1).scl(3.0, 0)
    rise(m, 20, 8, ["#B8A6FF", "#8A6BFF", "#FFFFFF"], height=(20, 40), size=(0.5, 1), t0=0.2, life=(1.2, 2.0), name="m")


@fx("arcade_gameover", 3.0)
def arcade_gameover(m):
    t1 = text(m.root, "GAME", [0, 42, 0], 2, "#FF3B3B", name="game", depth=2)
    t2 = text(m.root, "OVER", [0, 30, 0], 2, "#FF3B3B", name="over", depth=2)
    for k, b in enumerate((t1, t2)):
        b.scl(0, 0, "step").scl(0.2 + k * 0.25, 0).scl(0.3 + k * 0.25, 1)
        for i in range(6):  # мигание по-аркадному
            b.scl(1.2 + i * 0.25, 0 if i % 2 else 1, "step")
        b.scl(2.7, 1).scl(3.0, 0)
    frame = m.bone("frame", [0, 36, 0])
    for s in (-1, 1):
        frame.box([0, 36 + s * 12, 1], [32, 1.2, 1], "#3B6BFF")
        frame.box([s * 16, 36, 1], [1.2, 24, 1], "#3B6BFF")
    frame.appear(0, 0.2).scl(2.7, 1).scl(3.0, 0)
    coins = burst(m, 10, [0, 4, 0], ["#FFD93B", "#F5B800"], speed=(6, 12), up=(18, 26), size=(2, 2.5), t0=0.4,
                  life=(1.0, 1.4), spin=720, name="coin")


@fx("angelic_bless", 3.0)
def angelic_bless(m):
    beam = m.bone("beam", [0, 0, 0])
    beam.box([0, 30, 0], [12, 60, 12], ("glow", "#FFF0B0"))
    beam.box([0, 30, 0], [7, 60, 7], "#FFFFFF")
    beam.scl(0, (0, 1, 0)).scl(0.4, 1, "catmullrom").scl(2.5, 1).scl(3.0, (0, 1, 0))
    halo = ring(m, [0, 38, 0], 5, 16, "#FFD93B", size=(2.2, 0.8, 1), name="halo")
    halo.appear(0.3, 0.7).pos(0.3, (0, 0, 0)).pos(3.0, (0, 24, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    halo.rot(0, (0, 0, 0)).rot(3.0, (0, 360, 0))
    wings = m.bone("wings", [0, 22, 3])
    for s in (-1, 1):
        w = wings.bone(f"wing{s}", [s * 2, 24, 3])
        for j in range(5):
            w.box([s * (4 + j * 2.6), 26 - j * 1.6, 4], [3, 12 - j * 1.6, 1], "#FFFFFF" if j % 2 else "#EEF3FF")
        w.rot(0.5, (0, 0, 0)).rot(1.0, (0, 0, s * 25)).rot(1.5, (0, 0, -s * 5)).rot(2.0, (0, 0, s * 25)).rot(2.5, (0, 0, 0))
    wings.appear(0.4, 0.8).pos(0.8, (0, 0, 0)).pos(3.0, (0, 22, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    rise(m, 24, 8, ["#FFFFFF", "#FFF2B0", "#FFE680"], height=(20, 40), size=(0.5, 1.1), t0=0.3, life=(1.2, 2.0), name="spark")


@fx("liquid_meltdown", 3.0)
def liquid_meltdown(m):
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55")
    body.scl(0.3, 1).scl(2.0, (1.6, 0.05, 1.6), "catmullrom").scl(2.1, 0)
    puddle = m.bone("puddle", [0, 0, 0])
    for i in range(12):
        a = math.tau * i / 12
        puddle.box([math.cos(a) * 7, 0.3, math.sin(a) * 7], [6, 0.6, 6], "#5E7FA0")
    puddle.box([0, 0.4, 0], [12, 0.7, 12], "#7896B4")
    puddle.box([3, 0.8, -3], [3, 0.2, 2], "#C8D8E8")
    puddle.scl(0, 0, "step").scl(0.6, 0).scl(2.2, 1.3, "catmullrom").scl(2.7, 1.3).scl(3.0, 0)
    r = m.rng
    for i in range(10):
        c = [r.uniform(-5, 5), r.uniform(10, 28), -2.5]
        d = m.bone(f"drip{i}", c)
        d.box(c, [1.2, 2, 1.2], "#5E7FA0")
        t0 = r.uniform(0.4, 1.6)
        d.life(t0, t0 + 0.1, t0 + 0.5, t0 + 0.55).pos(t0, (0, 0, 0)).pos(t0 + 0.55, (0, -c[1], 0), "catmullrom")


@fx("hellfire_burn", 3.0)
def hellfire_burn(m):
    r = m.rng
    fire = ["#FF3B00", "#FF7A00", "#FFC400", "#FFE680", "#C21800"]
    base = ring(m, [0, 0.3, 0], 8, 18, "#3A0A00", size=(4, 0.5, 4), name="scorch")
    base.box([0, 0.2, 0], [14, 0.4, 14], "#1E0500")
    base.appear(0, 0.3).scl(2.7, 1).scl(3.0, 0)
    for i in range(30):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 8)
        c = [math.cos(a) * rr, 0, math.sin(a) * rr]
        h = r.uniform(6, 22) * (1 - rr / 12)
        b = m.bone(f"fl{i}", c)
        b.box([c[0], h / 2, c[2]], [r.uniform(1.5, 3), h, r.uniform(1.5, 3)], ("fire", "#FF7A00"))
        b.scl(0, (1, 0, 1))
        t = r.uniform(0, 0.3)
        for k in range(8):  # трепещет
            b.scl(t + k * 0.3, (1, r.uniform(0.6, 1.25), 1), "catmullrom")
        b.scl(2.6, 1).scl(3.0, (1, 0, 1))
    body = humanoid(m.root, ("ash", "#2B1A14"), ("ash", "#3A241A"), face="facehollow")
    body.scl(0.3, 1).scl(1.8, (0.9, 0.9, 0.9)).scl(2.2, 0)
    rise(m, 26, 8, ["#FFC400", "#FF7A00", "#FFE680"], height=(20, 40), size=(0.4, 0.9), t0=0.2, life=(0.8, 1.4), name="em")
    rise(m, 12, 6, ["#3B3B3B", "#555555"], height=(24, 40), size=(2, 4), t0=0.6, life=(1.2, 1.8), y0=(20, 28), name="smoke", spin=60)


@fx("imposter_instinct", 2.8)
def imposter_instinct(m):
    # люк в полу: из темноты светятся глаза, жертву утягивает вниз, люк захлопывается
    hatch = m.bone("hatch", [0, 0, 0])
    hatch.box([0, 0.2, 0], [16, 0.4, 16], "#0B0B0E")
    for s in (-1, 1):
        hatch.box([s * 8.5, 0.5, 0], [1, 1, 17], "#5A5F66")
        hatch.box([0, 0.5, s * 8.5], [17, 1, 1], "#5A5F66")
    hatch.appear(0, 0.2).scl(2.5, 1).scl(2.8, 0)
    for s in (-1, 1):
        lid = m.bone(f"lid{s}", [s * 8, 0.6, 0])
        lid.box([s * 4, 0.6, 0], [8, 0.8, 16], ("metal", "#7A8088"))
        for j in range(3):
            lid.box([s * 4, 1.1, -5 + j * 5], [7, 0.3, 1], "#4A4F56")
        lid.rot(0, (0, 0, s * -100)).rot(0.3, (0, 0, s * -100)).rot(2.0, (0, 0, s * -100)).rot(2.2, (0, 0, 0))
        lid.appear(0, 0.2).scl(2.5, 1).scl(2.8, 0)
    eyes = m.bone("eyes", [0, 1, 0])
    for s in (-1, 1):
        eyes.box([s * 2.5, 1.2, -3], [2, 0.4, 1], ("glow", "#FF2020"))
    eyes.life(0.3, 0.4, 0.9, 1.0)
    for k in range(3):
        eyes.scl(0.5 + k * 0.12, (1, 0, 1), "step").scl(0.56 + k * 0.12, 1, "step")
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55")
    body.pos(0.9, (0, 0, 0)).pos(1.3, (0, 4, 0), "catmullrom").pos(1.8, (0, -36, 0), "catmullrom")
    body.rot(0.9, (0, 0, 0)).rot(1.3, (-15, 0, 0)).scl(1.8, 1).scl(1.82, 0)
    burst(m, 14, [0, 1, 0], ["#5A5F66", "#0B0B0E", "#FF2020"], speed=(6, 12), up=(10, 18), size=(0.6, 1.4), t0=2.2, life=(0.5, 0.7), name="dust")


@fx("colorful_explosion", 2.4)
def colorful_explosion(m):
    cols = ["#FF3B3B", "#FF9F1C", "#FFE14D", "#3BE87A", "#3BB8FF", "#9B5BFF", "#FF5BC8"]
    flash = m.bone("flash", [0, 16, 0])
    flash.box([0, 16, 0], [10, 10, 10], "#FFFFFF")
    flash.box([0, 16, 0], [12, 12, 12], "#FFF2B0", rot=[45, 45, 0])
    flash.scl(0, 0).scl(0.12, 1.6).scl(0.3, 0)
    shockwave(m, [0, 2, 0], "#FFE14D", 0.05, 0.6, 30)
    burst(m, 46, [0, 16, 0], cols, speed=(14, 30), up=(8, 24), size=(1.2, 2.6), t0=0.08, life=(1.0, 1.6), name="c")
    burst(m, 30, [0, 16, 0], cols, speed=(6, 14), up=(14, 26), size=(1, 1.6), t0=0.15, life=(1.6, 2.2), gravity=14,
          spin=900, flat=True, name="confetti")


@fx("feather_scatter", 3.0)
def feather_scatter(m):
    r = m.rng
    cols = ["#FFFFFF", "#F2F2F2", "#E6E6E6", "#FFF8EE"]
    poof = m.bone("poof", [0, 16, 0])
    for i in range(8):
        a = math.tau * i / 8
        poof.box([math.cos(a) * 3, 16 + math.sin(a) * 3, 0], [5, 5, 5], cols[i % 4])
    poof.scl(0, 0).scl(0.15, 1.6).scl(0.4, 0)
    for i in range(22):
        c = [0, 16, 0]
        b = m.bone(f"f{i}", c)
        b.box([0, 16, 0], [1.2, 0.3, 5], r.choice(cols))
        b.box([0, 16, -2.7], [0.4, 0.4, 1.2], "#CFCFCF")
        a = r.uniform(0, math.tau)
        v = r.uniform(8, 18)
        t0 = r.uniform(0, 0.15)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.05, 1)
        # быстрый разлёт и медленное плавное падение с покачиванием
        pts = [(0, 0, 0)]
        for k in range(1, 9):
            tt = k * 0.33
            out = v * (1 - math.exp(-tt * 3)) / 3 * 3
            y = 10 * (1 - math.exp(-tt * 4)) - 5 * tt
            sway = math.sin(tt * 5 + i) * 2
            pts.append((math.cos(a) * out + sway, max(-15, y), math.sin(a) * out))
        for k, p in enumerate(pts):
            b.pos(t0 + k * 0.33, p, "catmullrom")
            b.rot(t0 + k * 0.33, (math.sin(k + i) * 35, k * 40 + i * 20, math.cos(k * 1.3 + i) * 35), "catmullrom")
        b.scl(2.6, 1).scl(3.0, 0)


@fx("nature_reclaim", 3.2)
def nature_reclaim(m):
    r = m.rng
    grass = m.bone("grass", [0, 0, 0])
    for i in range(40):
        a = r.uniform(0, math.tau)
        rr = r.uniform(1, 11)
        h = r.uniform(2, 6)
        grass.box([math.cos(a) * rr, h / 2, math.sin(a) * rr], [0.8, h, 0.8], r.choice(["#4CAF50", "#3E8E41", "#6CC66F"]))
    grass.scl(0, (1, 0, 1)).scl(0.8, 1, "catmullrom").scl(2.8, 1).scl(3.2, (1, 0, 1))
    for k in range(4):
        a = math.tau * k / 4 + 0.4
        base = [math.cos(a) * 5, 0, math.sin(a) * 5]
        vine = m.bone(f"vine{k}", base)
        for j in range(8):
            y = j * 3.6
            vine.box([base[0] + math.sin(j * 0.9 + k) * 1.5, y + 1.8, base[2]], [1.4, 3.8, 1.4], "#2E7D32")
            if j % 2:
                vine.box([base[0] + 1.8, y + 2, base[2]], [2.4, 0.4, 1.6], "#66BB6A")
        vine.box([base[0], 30, base[2]], [3, 3, 3], ["#FF6FA8", "#FFD93B", "#FFFFFF", "#B36BFF"][k])
        vine.box([base[0], 30, base[2]], [1.2, 3.4, 1.2], "#FFE680")
        vine.scl(0, (1, 0, 1)).scl(0.4 + k * 0.1, (1, 0, 1)).scl(1.6 + k * 0.1, 1, "catmullrom").scl(2.8, 1).scl(3.2, (1, 0, 1))
        vine.rot(0, (0, 0, 0)).rot(1.8, (0, 0, 0)).rot(2.6, (0, 0, (k % 2 * 2 - 1) * 6))
    rise(m, 16, 10, ["#8BC34A", "#CDDC39", "#FF6FA8"], height=(10, 24), size=(0.6, 1.2), t0=1.2, life=(1.2, 1.8), name="pollen")


@fx("dissolve_into_ash", 3.0)
def dissolve_into_ash(m):
    r = m.rng
    ash = [("ash", c) for c in ("#3A3A3A", "#555555", "#2A2A2A", "#7A7A7A", "#1E1E1E")]
    idx = 0
    for gy in range(10):
        for gx in range(-2, 3):
            if gy > 7 and abs(gx) > 1:
                continue
            c = [gx * 3.2, 1.6 + gy * 3.2, 0]
            b = m.bone(f"a{idx}", c)
            idx += 1
            b.box(c, [3, 3, 3], r.choice(ash))
            if r.random() < 0.25:
                b.box([c[0], c[1], c[2] - 1.6], [1.2, 1.2, 0.2], "#FF6A00")  # тлеющие угольки
            t0 = 0.3 + (9 - gy) * 0.06 + r.uniform(0, 0.6)
            L = r.uniform(1.2, 1.8)
            b.pos(t0, (0, 0, 0)).pos(t0 + L, (r.uniform(-6, 10), r.uniform(10, 28), r.uniform(-6, 6)), "catmullrom")
            b.rot(t0, (0, 0, 0)).rot(t0 + L, (r.uniform(-200, 200), r.uniform(-200, 200), 0))
            b.scl(t0, 1).scl(t0 + 0.3, 0.6).scl(t0 + L, 0)
    pile = m.bone("pile", [0, 0, 0])
    pile.box([0, 0.6, 0], [10, 1.2, 8], ("ash", "#3A3A3A"))
    pile.box([1, 1.4, 0], [5, 0.8, 4], "#555555")
    pile.appear(0.8, 1.4).scl(2.6, 1).scl(3.0, 0)


@fx("hologram_flicker_out", 2.6)
def hologram_flicker_out(m):
    holo = humanoid(m.root, ("digital", "#3BE8FF"), ("digital", "#9BF5FF"), name="holo", face="facehollow")
    for gy in range(0, 34, 4):  # полосы развёртки
        holo.box([0, gy + 0.5, -2.2], [9, 0.4, 0.2], "#FFFFFF")
    base = m.bone("base", [0, 0, 0])
    base.box([0, 0.4, 0], [12, 0.8, 12], "#1B3B4A")
    base.box([0, 0.9, 0], [8, 0.3, 8], "#3BE8FF")
    base.appear(0, 0.2).scl(2.3, 1).scl(2.6, 0)
    seq = [(0.0, 1), (0.6, 0), (0.66, 1), (0.9, 0), (0.95, 1), (1.3, 0), (1.34, 1), (1.45, 0), (1.5, 1)]
    for t, v in seq:
        holo.scl(t, 1 if v else (1, 0.02, 1), "step")
    holo.pos(0.6, (0, 0, 0), "step").pos(0.66, (1.5, 0, 0), "step").pos(0.75, (0, 0, 0), "step").pos(1.34, (-1.5, 0, 0), "step").pos(1.4, (0, 0, 0), "step")
    holo.scl(1.6, 1).scl(2.0, (0.02, 1, 0.02)).scl(2.1, 0)
    beam = m.bone("beam", [0, 0, 0])
    beam.box([0, 18, 0], [0.6, 36, 0.6], "#9BF5FF")
    beam.life(1.9, 2.0, 2.1, 2.3)


@fx("void_collapse", 2.8)
def void_collapse(m):
    sphere = m.bone("void", [0, 16, 0])
    for i in range(3):
        sphere.box([0, 16, 0], [10, 10, 10], ("rune", "#5A1A90") if i == 0 else "#08020F", rot=[i * 30, i * 30, 0])
    sphere.scl(0, 0).scl(0.6, 1.4, "catmullrom").scl(1.8, 1.4).scl(2.2, 0)
    sphere.rot(0, (0, 0, 0)).rot(2.2, (180, 540, 0))
    disk = ring(m, [0, 16, 0], 11, 24, "#9B30FF", size=(3.2, 0.6, 2), name="disk")
    disk2 = ring(m, [0, 16, 0], 14, 28, "#4A1080", size=(3, 0.4, 2), name="disk2")
    for d, sp in ((disk, 720), (disk2, -540)):
        d.scl(0, 0).scl(0.5, 1, "catmullrom").scl(1.8, 1).scl(2.2, 0)
        d.rot(0, (20, 0, 10)).rot(2.2, (20, sp, 10))
    r = m.rng
    for i in range(22):  # кусочки затягивает внутрь по спирали
        a = r.uniform(0, math.tau)
        d0 = r.uniform(16, 26)
        c = [math.cos(a) * d0, 16 + r.uniform(-8, 8), math.sin(a) * d0]
        b = m.bone(f"bit{i}", c)
        b.box(c, [1.4, 1.4, 1.4], r.choice(["#B36BFF", "#FFFFFF", "#6A2CB0"]))
        t0 = r.uniform(0.2, 1.0)
        b.life(t0, t0 + 0.1, t0 + 0.7, t0 + 0.8)
        b.pos(t0, (0, 0, 0)).pos(t0 + 0.8, (-c[0], 16 - c[1], -c[2]), "catmullrom")
    flash = m.bone("flash", [0, 16, 0])
    flash.box([0, 16, 0], [4, 4, 4], "#FFFFFF")
    flash.life(2.15, 2.25, 2.3, 2.5).scl(2.25, 3)
    burst(m, 18, [0, 16, 0], ["#B36BFF", "#FFFFFF"], speed=(16, 26), up=(-4, 6), size=(0.6, 1.2), t0=2.2, gravity=0, life=(0.4, 0.6), name="out")


@fx("kfx_abstracted", 3.0)
def kfx_abstracted(m):
    cols = ["#FF3B3B", "#3B6BFF", "#FFD93B", "#FFFFFF", "#111111"]
    r = m.rng
    for i in range(9):
        a = math.tau * i / 9
        c = [math.cos(a) * 10, 16 + math.sin(a * 2) * 6, math.sin(a) * 10]
        b = m.bone(f"shape{i}", [0, 16, 0])
        kind = i % 3
        if kind == 0:
            b.box(c, [5, 5, 5], cols[i % 5])
        elif kind == 1:
            b.box(c, [8, 1.2, 1.2], cols[i % 5])
            b.box(c, [1.2, 8, 1.2], cols[(i + 1) % 5])
        else:
            b.box(c, [6, 6, 0.6], cols[i % 5], rot=[0, 0, 45])
        b.appear(i * 0.08, i * 0.08 + 0.4)
        b.rot(0, (0, 0, 0)).rot(2.0, (r.choice([-1, 1]) * 90, 540, 0), "catmullrom")
        b.scl(1.8, 1).scl(2.3, 0.05, "catmullrom").scl(2.4, 0)
    core = m.bone("core", [0, 16, 0])
    core.box([0, 16, 0], [6, 6, 6], "#FFFFFF")
    core.box([0, 16, 0], [4, 8, 4], "#111111", rot=[0, 45, 0])
    core.scl(0, 0, "step").scl(2.1, 0).scl(2.4, 1.5).scl(2.7, 0)
    core.rot(2.1, (0, 0, 0)).rot(2.7, (90, 180, 0))


@fx("kfx_acidic_corrosion", 3.0)
def kfx_acidic_corrosion(m):
    acid = [("acid", c) for c in ("#7CFF3B", "#4FD11E", "#B8FF7A", "#2E9A0E")]
    puddle = m.bone("acid", [0, 0, 0])
    for i in range(12):
        a = math.tau * i / 12
        puddle.box([math.cos(a) * 7, 0.3, math.sin(a) * 7], [6, 0.6, 6], acid[i % 4])
    puddle.box([0, 0.4, 0], [12, 0.7, 12], acid[0])
    puddle.scl(0, 0).scl(0.8, 1.3, "catmullrom").scl(2.6, 1.3).scl(3.0, 0)
    body = humanoid(m.root, "#4F6E96", "#C9A88A", legs="#2E3A55")
    r = m.rng
    for i in range(20):
        c = [r.uniform(-7, 7), r.uniform(1, 30), -2.4]
        s = body.bone(f"burn{i}", c)
        s.box(c, [r.uniform(1.5, 3), r.uniform(1.5, 3), 0.6], r.choice(["#3A5A10", "#7CFF3B", "#20300A"]))
        s.appear(r.uniform(0.1, 1.0), 1.2)
    body.scl(0.8, 1).scl(2.0, (0.8, 0.05, 0.8), "catmullrom").scl(2.05, 0)
    for i in range(14):  # пузыри кислоты
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 8)
        c = [math.cos(a) * rr, 1, math.sin(a) * rr]
        b = m.bone(f"bub{i}", c)
        b.box(c, [1.6, 1.6, 1.6], r.choice(acid))
        t0 = r.uniform(0.4, 2.2)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.3, 1.4).scl(t0 + 0.35, 0)
    rise(m, 20, 8, ["#B8FF7A", "#D8FFB0", "#7CFF3B"], height=(12, 26), size=(1.5, 3), t0=0.6, life=(1.2, 1.8), y0=(1, 4), name="fume", spin=60)


def gear(parent, center, radius, teeth, color, name, axis="z", thick=1.2):
    b = parent.bone(name, center)
    for i in range(teeth):
        a = math.tau * i / teeth
        if axis == "z":
            p = [center[0] + math.cos(a) * radius, center[1] + math.sin(a) * radius, center[2]]
            b.box(p, [radius * 0.7, 1.6, thick], color, rot=[0, 0, math.degrees(a)])
        else:
            p = [center[0] + math.cos(a) * radius, center[1], center[2] + math.sin(a) * radius]
            b.box(p, [radius * 0.7, thick, 1.6], color, rot=[0, -math.degrees(a), 0])
    hub = [radius * 1.1, radius * 1.1, thick * 1.1] if axis == "z" else [radius * 1.1, thick * 1.1, radius * 1.1]
    b.box(center, hub, color)
    b.box(center, [1.5, 1.5, thick * 1.4] if axis == "z" else [1.5, thick * 1.4, 1.5], "#3A2A10")
    return b


@fx("kfx_clockwork_disassembly", 3.0)
def kfx_clockwork_disassembly(m):
    brass, copper, steel = ("brass", "#C9A04A"), ("brass", "#B5693A"), ("steel", "#9AA3AB")
    r = m.rng
    specs = [([0, 18, -2], 6, 12, brass), ([8, 26, -1], 4, 8, copper), ([-8, 10, -1], 4.5, 9, steel),
             ([-7, 27, -3], 3, 7, brass), ([7, 9, -3], 3.5, 8, copper)]
    for i, (c, rad, n, col) in enumerate(specs):
        g = gear(m.root, c, rad, n, col, f"gear{i}")
        g.appear(0, 0.3 + i * 0.08)
        g.rot(0, (0, 0, 0)).rot(1.2, (0, 0, (1 if i % 2 else -1) * 240), "linear")
        a = r.uniform(0, math.tau)
        L = 1.2
        for k in range(6):
            tt = L * k / 5
            g.pos(1.2 + tt, (math.cos(a) * 14 * tt, max(-c[1] + rad, 14 * tt - 22 * tt * tt), math.sin(a) * 8 * tt - 4 * tt), "catmullrom")
        g.rot(2.4, (r.uniform(-180, 180), r.uniform(-180, 180), 720))
        g.scl(2.5, 1).scl(3.0, 0)
    for i in range(4):  # пружинки
        c = [r.uniform(-4, 4), 16, -2]
        s = m.bone(f"spring{i}", c)
        for j in range(6):
            s.box([c[0], c[1] - 3 + j * 1.1, c[2]], [3, 0.5, 3], steel, rot=[0, j * 30, 8])
        s.appear(0, 0.3)
        a = r.uniform(0, math.tau)
        s.pos(1.2, (0, 0, 0)).pos(1.6, (math.cos(a) * 10, 14, math.sin(a) * 10), "catmullrom").pos(2.4, (math.cos(a) * 18, -14, math.sin(a) * 18), "catmullrom")
        s.rot(1.2, (0, 0, 0)).rot(2.4, (360, 0, 180))
        s.scl(2.4, 1).scl(2.6, 0)
    burst(m, 20, [0, 18, -2], [brass, steel, ("brass", "#FFE680")], speed=(10, 18), up=(6, 14), size=(0.5, 1), t0=1.2, name="bolt")


@fx("kfx_frost_infection", 3.0)
def kfx_frost_infection(m):
    r = m.rng
    ice = [("ice", c) for c in ("#BFEFFF", "#8FD8F5", "#E8FBFF", "#6FC2E8")]
    for i in range(16):  # шипы льда растут из земли кругом
        a = math.tau * i / 16 + r.uniform(-0.1, 0.1)
        rr = r.uniform(4, 12)
        base = [math.cos(a) * rr, 0, math.sin(a) * rr]
        h = r.uniform(6, 16) * (1.2 - rr / 14)
        b = m.bone(f"spike{i}", base)
        b.box([base[0], h / 2, base[2]], [2.2, h, 2.2], r.choice(ice), rot=[r.uniform(-15, 15), 0, r.uniform(-15, 15)])
        b.box([base[0], h * 0.35, base[2]], [3, h * 0.5, 3], r.choice(ice))
        t0 = rr / 12 * 0.8
        b.scl(0, (1, 0, 1)).scl(t0, (1, 0, 1)).scl(t0 + 0.3, 1, "catmullrom").scl(2.3, 1).scl(2.5, (1.3, 0, 1.3))
    body = humanoid(m.root, ("ice", "#9ED8F0"), ("ice", "#CFEFFF"))
    body.box([0, 34, 0], [10, 2, 10], "#FFFFFF")
    body.scl(0, 0, "step").scl(0.5, 0).scl(0.55, 1).scl(2.3, 1).scl(2.32, 0)
    burst(m, 30, [0, 16, 0], ice, speed=(12, 24), up=(8, 20), size=(1.2, 3), t0=2.3, life=(0.6, 0.8), name="sh")
    rise(m, 20, 12, ["#FFFFFF", "#E8FBFF"], height=(10, 20), size=(0.5, 1), t0=0.2, life=(1.2, 2.0), name="snow")


@fx("kfx_graffiti_spray", 3.0)
def kfx_graffiti_spray(m):
    r = m.rng
    cols = ["#FF3BA8", "#3BE8FF", "#FFE14D", "#7CFF3B", "#9B5BFF"]
    can = m.bone("can", [10, 20, -6])
    can.box([10, 20, -6], [3, 7, 3], "#E0E0E0")
    can.box([10, 23.8, -6], [1.6, 1, 1.6], "#FF3BA8")
    can.box([10, 20, -6], [3.2, 3, 3.2], "#FF3BA8")
    can.appear(0, 0.2)
    for k in range(6):
        can.pos(k * 0.4, ((k % 2) * -14, (k % 3) * -6, 0), "catmullrom")
    can.rot(0, (0, 0, 20)).scl(2.5, 1).scl(2.8, 0)
    for i in range(26):  # кляксы краски на земле и в воздухе
        c = [r.uniform(-12, 12), 0.2 + r.uniform(0, 0.3), r.uniform(-12, 8)]
        if i % 3 == 0:
            c = [r.uniform(-10, 10), r.uniform(6, 28), -7]
        b = m.bone(f"splat{i}", c)
        s = r.uniform(2, 5)
        col = r.choice(cols)
        flat = (s, 0.3, s) if c[1] < 1 else (s, s, 0.3)
        b.box(c, flat, col, rot=[0, r.uniform(0, 90), 0] if c[1] < 1 else [0, 0, r.uniform(0, 90)])
        b.box(c, (s * 0.5, 0.35, s * 1.4) if c[1] < 1 else (s * 0.5, s * 1.4, 0.35), col)
        t0 = r.uniform(0.1, 2.0)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.12, 1.2).scl(t0 + 0.2, 1).scl(2.6, 1).scl(3.0, 0)
    tag = text(m.root, "OV", [0, 20, -7.5], 2.4, "#FF3BA8", name="tag", depth=0.4)
    tag.appear(1.2, 1.5).scl(2.6, 1).scl(3.0, 0)


@fx("kfx_ink_blots", 2.8)
def kfx_ink_blots(m):
    r = m.rng
    ink = [("liquid", c) for c in ("#0B0B12", "#1A1A2A", "#22223A")]
    for i in range(10):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, 10)
        c = [math.cos(a) * rr, 0.2, math.sin(a) * rr]
        b = m.bone(f"blot{i}", c)
        s = r.uniform(3, 7)
        b.box(c, (s, 0.4, s * 0.8), r.choice(ink), rot=[0, r.uniform(0, 90), 0])
        b.box([c[0] + s * 0.4, 0.25, c[2]], (s * 0.5, 0.45, s * 0.4), r.choice(ink))
        t0 = r.uniform(0.2, 1.0)
        b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.15, 1.2).scl(t0 + 0.3, 1).scl(2.4, 1).scl(2.8, 0)
    body = humanoid(m.root, ("liquid", "#14141E"), ("liquid", "#1E1E2C"), face="facehollow")
    body.scl(0, 0, "step").scl(0.0, 1).scl(0.4, 1).scl(1.4, (1.3, 0.05, 1.3), "catmullrom").scl(1.45, 0)
    burst(m, 24, [0, 18, 0], ink, speed=(8, 18), up=(10, 18), size=(1, 2.4), t0=0.3, life=(0.8, 1.2), name="drop")


@fx("kfx_magnetic_resonance", 3.0)
def kfx_magnetic_resonance(m):
    r = m.rng
    for s, col in ((-1, ("metal", "#E53935")), (1, ("metal", "#1E66E5"))):
        mag = m.bone(f"mag{s}", [s * 14, 16, 0])
        mag.box([s * 14, 16, 0], [3, 10, 3], col)
        mag.box([s * 11.5, 21, 0], [5, 3, 3], col)
        mag.box([s * 11.5, 11, 0], [5, 3, 3], col)
        mag.box([s * 9.5, 21, 0], [1.2, 3.1, 3.1], ("steel", "#DDDDDD"))
        mag.box([s * 9.5, 11, 0], [1.2, 3.1, 3.1], ("steel", "#DDDDDD"))
        mag.scl(0, 0).scl(0.4, 1, "catmullrom").scl(2.6, 1).scl(3.0, 0)
        mag.pos(0.4, (s * 4, 0, 0)).pos(1.0, (0, 0, 0), "catmullrom")
        for k in range(6):
            mag.rot(1.0 + k * 0.12, (0, 0, (k % 2 * 2 - 1) * 4))
    for k in range(4):
        rg = ring(m, [0, 16, 0], 6 + k * 2, 16, ["#B36BFF", "#8A9BFF"][k % 2], size=(1.8, 0.5, 0.5), name=f"field{k}")
        rg.rot(0, (90, 0, 0)).rot(3.0, (90, 0, 360 * (1 if k % 2 else -1)))
        rg.scl(0, 0, "step").scl(0.8 + k * 0.1, 0).scl(1.0 + k * 0.1, 1).scl(2.6, 1).scl(2.8, 0)
    for i in range(18):  # металлические кусочки летают по орбите между магнитами
        c = [r.uniform(-6, 6), r.uniform(4, 28), r.uniform(-6, 6)]
        b = m.bone(f"bit{i}", [0, 16, 0])
        b.box(c, [1.2, 1.2, 1.2], r.choice(["#9AA3AB", "#C0C8D0", "#6F7880"]))
        b.appear(0.8, 1.0)
        b.rot(0.8, (0, 0, 0)).rot(2.6, (r.uniform(-90, 90), 720 * r.choice([-1, 1]), 0))
        b.scl(2.5, 1).scl(2.6, 1.6).scl(2.7, 0)
    burst(m, 16, [0, 16, 0], ["#B36BFF", "#FFFFFF"], speed=(14, 22), up=(-2, 6), size=(0.5, 1), t0=2.6, gravity=0, life=(0.3, 0.4), name="zap")


@fx("kfx_origami_fold", 3.2)
def kfx_origami_fold(m):
    paper = [("paper", c) for c in ("#FFFFFF", "#F2EFE8", "#E8E3D8", "#FF6F6F")]
    crane = m.bone("crane", [0, 14, 0])
    crane.box([0, 14, 0], [4, 3, 8], paper[0], rot=[0, 0, 45])  # тело
    neck = crane.bone("neck", [0, 15, -4])
    neck.box([0, 18, -6], [1, 7, 1.2], paper[1], rot=[-35, 0, 0])
    neck.box([0, 21.5, -8.2], [1, 1.2, 2.4], paper[3])
    tail = crane.bone("tail", [0, 15, 4])
    tail.box([0, 18, 6], [1, 7, 1.2], paper[1], rot=[35, 0, 0])
    for s in (-1, 1):
        w = crane.bone(f"w{s}", [s * 1.5, 15, 0])
        w.box([s * 6, 15, 0], [10, 0.3, 6], paper[2], rot=[0, 0, -s * 8])
        w.rot(0, (0, 0, s * 90)).rot(0.9, (0, 0, s * 90)).rot(1.4, (0, 0, 0), "catmullrom")
        for k in range(6):
            w.rot(1.6 + k * 0.25, (0, 0, s * (25 if k % 2 else -20)), "catmullrom")
    # лист бумаги складывается: сначала плоский квадрат, потом "собирается" в журавлика
    sheet = m.bone("sheet", [0, 14, 0])
    for gx in range(4):
        for gz in range(4):
            sheet.box([-6 + gx * 4, 14, -6 + gz * 4], [3.9, 0.3, 3.9], paper[(gx + gz) % 2])
    sheet.appear(0, 0.3).rot(0.3, (0, 0, 0)).rot(0.7, (0, 0, 90)).rot(0.9, (90, 0, 90))
    sheet.scl(0.7, (1, 1, 0.5)).scl(0.9, (0.2, 1, 0.2)).scl(1.0, 0)
    neck.rot(1.0, (40, 0, 0)).rot(1.3, (0, 0, 0))
    tail.rot(1.0, (-40, 0, 0)).rot(1.3, (0, 0, 0))
    crane.scl(0, 0, "step").scl(0.85, 0).scl(1.1, 1, "catmullrom")
    crane.pos(1.4, (0, 0, 0)).pos(3.2, (6, 36, 10), "catmullrom")
    crane.rot(1.4, (0, 0, 0)).rot(3.2, (-15, 180, 0), "catmullrom")
    crane.scl(2.9, 1).scl(3.2, 0)


@fx("kfx_plasma_orb", 2.8)
def kfx_plasma_orb(m):
    r = m.rng
    orb = m.bone("orb", [0, 18, 0])
    orb.box([0, 18, 0], [8, 8, 8], ("orb", "#FF5BFF"))
    orb.box([0, 18, 0], [9, 9, 9], ("orb", "#B33BFF"), rot=[45, 45, 0])
    orb.box([0, 18, 0], [5, 5, 5], "#FFFFFF")
    orb.scl(0, 0).scl(0.5, 1, "catmullrom")
    for k in range(10):
        orb.scl(0.5 + k * 0.15, 1 + (0.15 if k % 2 else -0.05))
    orb.scl(2.1, 1).scl(2.25, 2).scl(2.3, 0)
    orb.rot(0, (0, 0, 0)).rot(2.3, (360, 720, 0))
    for i in range(8):  # молнии-дуги вокруг шара
        arc = m.bone(f"arc{i}", [0, 18, 0])
        a = math.tau * i / 8
        prev = [0, 18, 0]
        for j in range(4):
            d = 4 + j * 2.8
            p = [math.cos(a) * d + r.uniform(-1.2, 1.2), 18 + r.uniform(-3, 3), math.sin(a) * d + r.uniform(-1.2, 1.2)]
            mid = [(p[k] + prev[k]) / 2 for k in range(3)]
            ln = math.dist(p, prev)
            arc.box(mid, [ln, 0.5, 0.5], "#F5C8FF", rot=[0, -math.degrees(math.atan2(p[2] - prev[2], p[0] - prev[0])), 0])
            prev = p
        t0 = 0.5 + r.uniform(0, 0.3)
        for k in range(8):
            arc.scl(t0 + k * 0.18, 1 if (k + i) % 2 else 0, "step")
        arc.rot(0, (0, 0, 0)).rot(2.2, (0, 200 * (1 if i % 2 else -1), 0))
        arc.scl(2.2, 0, "step")
    for k in range(2):
        shockwave(m, [0, 18, 0], ["#FF5BFF", "#FFFFFF"][k], 2.25 + k * 0.08, 2.75, 30, name=f"w{k}")
    burst(m, 26, [0, 18, 0], ["#FF5BFF", "#FFFFFF", "#B33BFF"], speed=(16, 28), up=(-4, 8), size=(0.6, 1.2), t0=2.25, gravity=4, life=(0.4, 0.55), name="sp")


@fx("kfx_pure_form", 3.0)
def kfx_pure_form(m):
    pillar = m.bone("pillar", [0, 0, 0])
    pillar.box([0, 32, 0], [10, 64, 10], ("glow", "#DFF4FF"))
    pillar.box([0, 32, 0], [14, 64, 14], "#EAF6FF")
    pillar.scl(0, (0, 1, 0)).scl(0.3, 1, "catmullrom").scl(2.4, 1).scl(3.0, (0, 1, 0))
    gem = m.bone("gem", [0, 20, 0])
    gem.box([0, 20, 0], [6, 6, 6], ("gem", "#BFEFFF"), rot=[45, 0, 45])
    gem.box([0, 20, 0], [4, 10, 4], ("gem", "#8FD8F5"), rot=[0, 45, 0])
    gem.scl(0, 0, "step").scl(0.4, 0).scl(0.8, 1.2, "catmullrom").scl(2.5, 1.2).scl(3.0, 0)
    gem.rot(0.4, (0, 0, 0)).rot(3.0, (0, 720, 0))
    gem.pos(0.8, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom")
    for k in range(3):
        rg = ring(m, [0, 20, 0], 8 + k * 3, 12, "#FFFFFF", size=(1, 1, 1), name=f"orbit{k}")
        rg.rot(0, (k * 40, 0, k * 25)).rot(3.0, (k * 40, 360 * (1 if k % 2 else -1), k * 25))
        rg.appear(0.5 + k * 0.1, 0.9 + k * 0.1).pos(0.8, (0, 0, 0)).pos(3.0, (0, 26, 0), "catmullrom").scl(2.6, 1).scl(3.0, 0)
    rise(m, 26, 7, ["#FFFFFF", "#EAF6FF", "#CFF3FF"], height=(24, 44), size=(0.5, 1.1), t0=0.3, life=(1.2, 2.0), name="spark")
