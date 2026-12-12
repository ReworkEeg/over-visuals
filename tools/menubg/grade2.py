import sys
import numpy as np
from PIL import Image, ImageFilter

SRC, OUT = sys.argv[1], sys.argv[2]
rng = np.random.default_rng(7)

def blur(a, r):
    if a.ndim == 2:
        im = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8), 'L')
    else:
        im = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8))
    return np.asarray(im.filter(ImageFilter.GaussianBlur(r))).astype(np.float32) / 255

def lum(a):
    return a @ np.array([0.2126, 0.7152, 0.0722], np.float32)

shots = {
    # файл, линия горизонта воды, солнце, отражение, цвета
    'normal': dict(f='water_normal_1.png', y0=566, sun=(860, 70), refl=0.8, warm=(1.1, 1.03, 0.9), shadow=(0.97, 0.99, 1.03), glow=0.3, bloom=0.5, dark=0.92,
                   water=lambda a: (a[..., 2] > a[..., 0] + 0.06), sat=1.25, exp=1.05, glitter=1.0),
    'winter': dict(f='water_winter_0.png', y0=640, sun=(950, 60), refl=0.45, warm=(1.0, 1.02, 1.06), shadow=(0.94, 0.97, 1.06), glow=0.3, bloom=0.45, dark=0.9,
                   water=lambda a: (a[..., 2] > a[..., 0] + 0.04) & (lum(a) > 0.45), sat=1.1, exp=1.0, glitter=0.6),
    'halloween': dict(f='water_halloween_0.png', y0=540, sun=(955, 470), refl=0.75, warm=(1.25, 0.72, 0.62), shadow=(0.8, 0.72, 1.0), glow=0.45, bloom=0.7, dark=0.72,
                      water=lambda a: (a[..., 2] >= a[..., 1] - 0.02) & (a[..., 1] < 0.5), sat=1.15, exp=0.95, glitter=1.1),
}

for name, p in shots.items():
    a = np.asarray(Image.open(f"{SRC}/{p['f']}").convert('RGB')).astype(np.float32) / 255
    h, w, _ = a.shape
    a = np.clip(a * p['exp'], 0, 1)
    y0 = p['y0']
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    # ---- вода: отражение с рябью ----
    mask = p['water'](a) & (yy > y0 + 2)
    m = blur(mask.astype(np.float32), 2.0)
    dist = np.clip((yy - y0) / (h - y0), 0, 1)
    ripple = (np.sin(yy * 0.35 + np.sin(xx * 0.013) * 3) * 0.6 + np.sin(yy * 0.9 + xx * 0.02) * 0.4) * (2 + dist * 14)
    sx = np.clip(xx + ripple, 0, w - 1).astype(np.int32)
    sy = np.clip(2 * y0 - yy - ripple * 0.3, 0, h - 1).astype(np.int32)
    refl = a[sy, sx]
    refl = blur(refl, 1.4)
    fres = (0.95 - dist * 0.55) * p['refl']
    deep = a * np.array([0.55, 0.75, 0.85]) + np.array([0.0, 0.03, 0.06])
    water = deep * (1 - fres[..., None]) + refl * fres[..., None] * np.array([0.92, 0.97, 1.0])
    a = a * (1 - m[..., None]) + water * m[..., None]
    # солнечная дорожка: искры на ряби
    sxp, syp = p['sun']
    col = np.exp(-((xx - sxp) / (50 + dist * 170)) ** 2)
    sparkle = (rng.random((h, w)).astype(np.float32) > 0.99) * col * (0.4 + dist) * m * p['glitter']
    sp = blur(sparkle, 1.2) * 5 + blur(sparkle, 4) * 2
    a = a + sp[..., None] * np.array(p['warm'])
    # ---- цвет ----
    L = lum(a)[..., None]
    a = L + (a - L) * p['sat']
    a = np.clip(a, 0, 1.4)
    L = np.clip(lum(a), 0, 1)[..., None]
    a = a * (np.array(p['shadow']) * (1 - L) + np.array(p['warm']) * L)
    # ---- солнце и свечение ----
    d = np.sqrt((xx - sxp) ** 2 + (yy - syp) ** 2) / h
    a = a + ((np.exp(-d * 9) * 0.55 + np.exp(-d * 2.5) * 0.18) * (p['glow'] / 0.45))[..., None] * np.array(p['warm'])
    bright = np.clip((a - 0.62) / 0.4, 0, 1) ** 1.4
    a = a + (blur(bright, 12) * 0.6 + blur(bright, 40) * 0.8 + blur(bright, 110) * 0.6) * np.array(p['warm']) * p['bloom']
    # лучи
    src = Image.fromarray(np.clip(np.clip(bright, 0, 1) * (yy < y0)[..., None] * 255, 0, 255).astype(np.uint8))
    acc = np.zeros((h, w, 3), np.float32)
    n = 26
    for i in range(n):
        s = 1 + i * 0.03
        im = src.resize((int(w * s), int(h * s)), Image.BILINEAR)
        ox, oy = int(sxp * s - sxp), int(syp * s - syp)
        acc += np.asarray(im.crop((ox, oy, ox + w, oy + h))).astype(np.float32) / 255 * (1 - i / n)
    a = a + acc / (n / 2) * 0.45 * np.array(p['warm'])
    # ---- дымка вдали и глубина резкости ----
    haze = np.exp(-np.abs(yy - y0) / 140)
    a = a * (1 - haze[..., None] * 0.25) + haze[..., None] * 0.25 * np.array(p['warm']) * 0.85
    far = blur(np.clip(a, 0, 1), 2.2)
    focus = np.clip(1 - np.abs(yy - y0 - 260) / 520, 0, 1)
    a = a * focus[..., None] + far * (1 - focus[..., None]) + np.maximum(a - 1, 0) * (1 - focus[..., None])
    # ---- виньетка, тонмаппинг ----
    dv = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 * 0.9 + ((yy - h / 2) / (h / 2)) ** 2)
    a = a * (1 - np.clip(dv - 0.6, 0, 1) ** 1.6 * 0.7)[..., None]
    a = a / (1 + a * 0.18) * 1.12 * p['dark']
    img = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8)).resize((1600, 900), Image.LANCZOS)
    img.save(f"{OUT}/menu_bg_{name}.png", optimize=True)
    print(name, 'ok')
