"""Пиксельные текстуры 16x16 в стиле Майнкрафта: шум, светлая фаска сверху-слева, тень снизу-справа,
узоры материалов (камень с трещинами, лёд, стекло, металл, огонь, жидкость, бумага, листва...)."""
import math
from PIL import Image

# материалы, у которых грань всегда получает всю плитку целиком (рисунок важен целиком)
FULL = {"fire", "glow", "face", "facehollow", "eyes", "gem", "orb", "rune"}


def rgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) for i in (0, 2, 4)]


def mix(a, b, k):
    return [a[i] + (b[i] - a[i]) * k for i in range(3)]


def shade(c, k):
    return [c[i] * k for i in range(3)] if k < 1 else mix(c, [255, 255, 255], k - 1)


def clamp(c, a=255):
    return tuple(int(max(0, min(255, v))) for v in c) + (int(a),)


def bevel(px, x, y, c, hi=1.14, lo=0.78):
    if x == 0 or y == 0:
        return shade(c, hi)
    if x == 15 or y == 15:
        return shade(c, lo)
    return c


def make(kind, base, rng, alpha=1.0):
    b = rgb(base)
    img = Image.new("RGBA", (16, 16))
    P = [[list(b) for _ in range(16)] for _ in range(16)]
    n = lambda a: rng.uniform(-a, a)

    if kind == "plain":
        for y in range(16):
            for x in range(16):
                c = shade(b, 1 + n(0.06))
                P[y][x] = bevel(P, x, y, c)
    elif kind in ("stone", "rock"):
        for y in range(16):
            for x in range(16):
                P[y][x] = shade(b, 1 + n(0.13))
        for _ in range(3):  # трещины
            x, y = rng.randrange(16), rng.randrange(16)
            for _ in range(rng.randint(4, 8)):
                P[y][x] = shade(b, 0.62)
                x = max(0, min(15, x + rng.choice([-1, 0, 1])))
                y = max(0, min(15, y + rng.choice([0, 1])))
        for _ in range(6):  # блёстки
            P[rng.randrange(16)][rng.randrange(16)] = shade(b, 1.18)
        for y in range(16):
            for x in range(16):
                P[y][x] = bevel(P, x, y, P[y][x], 1.12, 0.72)
    elif kind == "ice":
        for y in range(16):
            for x in range(16):
                k = 1.08 - (x + y) / 60 + n(0.03)
                P[y][x] = shade(b, k)
        for d in (3, 9, 13):  # белые блики по диагонали
            for i in range(16):
                x, y = i, d - i // 2
                if 0 <= y < 16 and rng.random() < 0.8:
                    P[y][x] = mix(P[y][x], [255, 255, 255], 0.6)
        for y in range(16):
            for x in range(16):
                if x == 0 or y == 0:
                    P[y][x] = [250, 255, 255]
                elif x == 15 or y == 15:
                    P[y][x] = shade(b, 0.8)
    elif kind == "glass":
        for y in range(16):
            for x in range(16):
                P[y][x] = shade(b, 1.02 + n(0.02))
                if x in (0, 15) or y in (0, 15):
                    P[y][x] = shade(b, 0.82)
        for i in range(10):
            for d in (0, 1):
                x, y = 3 + i - d, 11 - i
                if 0 < x < 15 and 0 < y < 15:
                    P[y][x] = [255, 255, 255]
        P[3][11] = P[4][12] = [255, 255, 255]
    elif kind in ("metal", "brass", "steel"):
        rows = [1 + n(0.07) for _ in range(16)]
        for y in range(16):
            for x in range(16):
                k = rows[y] + n(0.02)
                if y in (3, 4):
                    k += 0.18
                P[y][x] = bevel(P, x, y, shade(b, k), 1.2, 0.7)
        for p in ((2, 2), (13, 2), (2, 13), (13, 13)):  # заклёпки
            P[p[1]][p[0]] = shade(b, 1.3)
    elif kind == "fire":
        stops = [(0.0, rgb("#B81400")), (0.35, rgb("#FF3B00")), (0.65, rgb("#FF8A00")), (0.88, rgb("#FFC400")), (1.0, rgb("#FFF0A0"))]
        for y in range(16):
            for x in range(16):
                t = y / 15 + n(0.08) + 0.06 * math.sin(x * 1.3 + y)
                t = max(0, min(1, t))
                for i in range(len(stops) - 1):
                    if stops[i][0] <= t <= stops[i + 1][0]:
                        k = (t - stops[i][0]) / (stops[i + 1][0] - stops[i][0])
                        P[y][x] = mix(stops[i][1], stops[i + 1][1], k)
                        break
    elif kind in ("liquid", "water", "acid", "slime"):
        for y in range(16):
            for x in range(16):
                k = 1 + 0.07 * math.sin((x + y * 0.5) * 0.9) + n(0.03)
                P[y][x] = shade(b, k)
        for _ in range(3):
            x, y = rng.randrange(1, 13), rng.randrange(1, 13)
            P[y][x] = P[y][x + 1] = P[y + 1][x] = mix(b, [255, 255, 255], 0.75)
        for y in range(16):
            for x in range(16):
                P[y][x] = bevel(P, x, y, P[y][x], 1.15, 0.8)
    elif kind == "paper":
        for y in range(16):
            for x in range(16):
                k = 1 - (x + y) / 200 + n(0.015)
                if x == y or x + y == 15:
                    k -= 0.06
                P[y][x] = bevel(P, x, y, shade(b, k), 1.03, 0.9)
    elif kind in ("leaf", "grass", "plant"):
        for y in range(16):
            for x in range(16):
                k = 1 + n(0.14)
                if x == 8 or abs(x - 8) == (15 - y) // 3:
                    k += 0.18
                P[y][x] = bevel(P, x, y, shade(b, k), 1.12, 0.75)
    elif kind == "ash":
        for y in range(16):
            for x in range(16):
                P[y][x] = shade(b, 1 + n(0.25))
        for _ in range(4):
            x, y = rng.randrange(16), rng.randrange(16)
            P[y][x] = rgb("#FF6A00")
            if x < 15:
                P[y][x + 1] = rgb("#FFB000")
    elif kind == "digital":
        for y in range(16):
            for x in range(16):
                k = 0.75 if x % 4 == 0 or y % 4 == 0 else 1.0 + n(0.05)
                P[y][x] = shade(b, k)
        for _ in range(5):
            P[rng.randrange(16)][rng.randrange(16)] = mix(b, [255, 255, 255], 0.7)
    elif kind == "skin":  # кожа акулы / животного: пятнышки и светлое брюхо снизу
        for y in range(16):
            for x in range(16):
                k = 1 + n(0.05) + (0.18 if y > 11 else 0)
                P[y][x] = bevel(P, x, y, shade(b, k), 1.1, 0.8)
        for _ in range(5):
            x, y = rng.randrange(1, 14), rng.randrange(1, 10)
            P[y][x] = shade(b, 0.82)
    elif kind == "cloth":
        for y in range(16):
            for x in range(16):
                k = 1 + n(0.05) + (0.05 if (x + y) % 4 == 0 else 0)
                P[y][x] = bevel(P, x, y, shade(b, k), 1.1, 0.75)
    elif kind in ("glow", "orb", "gem"):
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5) / 10.6
                P[y][x] = mix(mix(b, [255, 255, 255], 0.75), b, min(1, d * 1.2) ** 0.8)
                if kind == "gem" and (x == y or x + y == 15):
                    P[y][x] = mix(P[y][x], [255, 255, 255], 0.5)
        if kind != "glow":
            for y in range(16):
                for x in range(16):
                    P[y][x] = bevel(P, x, y, P[y][x], 1.1, 0.75)
    elif kind in ("face", "facehollow"):  # лицо: кожа, глаза, рот
        for y in range(16):
            for x in range(16):
                P[y][x] = bevel(P, x, y, shade(b, 1 + n(0.04)), 1.06, 0.85)
        dark = rgb("#1E1E28") if kind == "face" else rgb("#0A0A14")
        for x0 in (3, 10):
            for yy in (7, 8):
                for xx in (x0, x0 + 1, x0 + 2):
                    P[yy][xx] = [245, 245, 245] if kind == "face" else dark
            P[7][x0 + (2 if x0 < 8 else 0)] = dark
            P[8][x0 + (2 if x0 < 8 else 0)] = dark
        for xx in range(6, 10):
            P[12][xx] = shade(b, 0.65)
    elif kind == "eyes":  # светящиеся глаза в темноте
        for y in range(16):
            for x in range(16):
                P[y][x] = [8, 8, 12]
        for x0 in (3, 10):
            for xx in (x0, x0 + 1, x0 + 2):
                P[7][xx] = b
                P[8][xx] = mix(b, [255, 255, 255], 0.3)
    elif kind == "rune":
        for y in range(16):
            for x in range(16):
                P[y][x] = shade(b, 0.55 + n(0.05))
        for i in range(2, 14):
            P[i][7] = P[i][8] = mix(b, [255, 255, 255], 0.5)
            P[2 + abs(i - 8) // 2][i] = mix(b, [255, 255, 255], 0.5)
    else:
        return make("plain", base, rng, alpha)

    A = [[alpha] * 16 for _ in range(16)]
    if kind == "glass":  # рамка стекла плотная, середина прозрачная, блик ярче
        for y in range(16):
            for x in range(16):
                if x in (0, 15) or y in (0, 15):
                    A[y][x] = min(1, alpha + 0.4)
                elif P[y][x] == [255, 255, 255]:
                    A[y][x] = min(1, alpha + 0.3)
    if kind == "glow" and alpha < 1:  # свечение: к краям прозрачнее
        for y in range(16):
            for x in range(16):
                d = math.hypot(x - 7.5, y - 7.5) / 10.6
                A[y][x] = alpha * (1.15 - 0.5 * d)
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), clamp(P[y][x], max(0.06, min(1, A[y][x])) * 255))
    return img
