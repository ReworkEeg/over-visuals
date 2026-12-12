import sys
import numpy as np
from PIL import Image, ImageFilter

SRC = sys.argv[1]; OUT = sys.argv[2]
shots = {
    'normal': ('land_normal_0.png', dict(sun=(1900, 500), warm=(1.1, 1.0, 0.88), shadow=(0.88, 0.95, 1.08), sat=1.3, bloom=0.8, rays=0.45, exp=1.1)),
    'winter': ('land_winter_2.png', dict(sun=None, warm=(0.93, 1.0, 1.1), shadow=(0.88, 0.95, 1.12), sat=1.15, bloom=0.55, rays=0)),
    'halloween': ('land_halloween_1.png', dict(sun=(620, 470), warm=(1.12, 0.92, 0.95), shadow=(0.95, 0.85, 1.15), sat=1.25, bloom=0.9, rays=0.6, exp=1.55)),
}

def blur(a, r):
    im = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8))
    return np.asarray(im.filter(ImageFilter.GaussianBlur(r))).astype(np.float32) / 255

for name, (f, p) in shots.items():
    a = np.asarray(Image.open(f'{SRC}/{f}').convert('RGB')).astype(np.float32) / 255
    h, w, _ = a.shape
    a = np.clip(a * p.get('exp', 1.0), 0, 1)
    lum = a @ np.array([0.2126, 0.7152, 0.0722], np.float32)
    # насыщенность
    a = lum[..., None] + (a - lum[..., None]) * p['sat']
    a = np.clip(a, 0, 1)
    # S-кривая контраста
    a = a * a * (3 - 2 * a) * 0.55 + a * 0.45
    # цвет: тени и света разного оттенка
    lum = (a @ np.array([0.2126, 0.7152, 0.0722], np.float32))[..., None]
    a = a * (np.array(p['shadow']) * (1 - lum) + np.array(p['warm']) * lum)
    # свечение ярких мест
    bright = np.clip((a - 0.55) / 0.45, 0, 1) ** 1.5
    bl = blur(bright, 14) * 0.7 + blur(bright, 45) * 0.9 + blur(bright, 110) * 0.6
    a = a + bl * p['bloom'] * np.array(p['warm'])
    # лучи от солнца
    if p['sun'] and p['rays'] > 0:
        sx, sy = p['sun']
        src = Image.fromarray(np.clip(bright * 255, 0, 255).astype(np.uint8))
        acc = np.zeros((h, w, 3), np.float32)
        n = 28
        for i in range(n):
            s = 1 + i * 0.035
            im = src.resize((int(w * s), int(h * s)), Image.BILINEAR)
            ox, oy = int(sx * s - sx), int(sy * s - sy)
            acc += np.asarray(im.crop((ox, oy, ox + w, oy + h))).astype(np.float32) / 255 * (1 - i / n)
        acc /= n / 2
        a = a + acc * p["rays"] * np.array(p['warm'])
    # глубина резкости: дальний план и самые края мягко размыты
    far = blur(np.clip(a, 0, 1), 3.2)
    yy0, xx0 = np.mgrid[0:h, 0:w].astype(np.float32)
    m = np.clip(1 - np.abs(yy0 / h - p.get('focus', 0.62)) / 0.32, 0, 1) ** 1.5
    m = m * np.clip(1 - np.abs(xx0 / w - 0.5) / 0.75, 0, 1)
    a = a * m[..., None] + np.clip(a, 0, 1.5) * 0 + far * (1 - m[..., None]) + np.maximum(a - 1, 0) * (1 - m[..., None])
    # дымка в воздухе цвета света
    haze = np.clip(1 - yy0 / h * 1.6, 0, 1) ** 2
    a = a + haze[..., None] * np.array(p['warm']) * 0.06
    # виньетка
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    d = np.sqrt(((xx - w / 2) / (w / 2)) ** 2 * 0.9 + ((yy - h / 2) / (h / 2)) ** 2)
    a = a * (1 - np.clip(d - 0.55, 0, 1) ** 1.6 * 0.75)[..., None]
    # мягкий тонмаппинг и лёгкое зерно
    a = a / (1 + a * 0.12) * 1.1
    a = a + (np.random.default_rng(3).random((h, w, 1)).astype(np.float32) - 0.5) * 0.015
    img = Image.fromarray(np.clip(a * 255, 0, 255).astype(np.uint8)).resize((1600, 900), Image.LANCZOS)
    img.save(f'{OUT}/menu_bg_{name}.png', optimize=True)
    print(name, 'ok')
