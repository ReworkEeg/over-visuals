"""Мини-библиотека для генерации .bbmodel (Blockbench, free format) под парсер BBModel.java мода.

Соглашения парсера (см. BBModel.bone): позиция анимации по X вычитается, повороты X и Y вычитаются.
Здесь всё задаётся "по-честному" (как в JOML: +x вправо по модели, повороты против часовой),
а при записи ключей знаки переворачиваются.
Модель смотрит в -Z (к игроку). Земля - y=0, 16 пикселей = 1 блок.
"""
import base64, io, json, math, random, uuid as _uuid
from PIL import Image
import materials as MAT

DIRS = ["north", "east", "south", "west", "up", "down"]


def uid():
    return str(_uuid.uuid4())


class Bone:
    def __init__(self, model, name, pivot):
        self.model = model
        self.name = name
        self.uuid = uid()
        self.pivot = [round(v, 3) for v in pivot]
        self.children = []
        self.keys = []  # (channel, time, xyz, interp)

    # ---- геометрия ----
    def cube(self, frm, to, color, rot=None, origin=None, shade=True, faces=None):
        """color: "#RRGGBB" (материал plain) или ("материал", "#RRGGBB"); faces - свои материалы граней."""
        m = self.model
        f = [min(frm[i], to[i]) for i in range(3)]
        t = [max(frm[i], to[i]) for i in range(3)]
        for i in range(3):  # без плоских граней
            if t[i] - f[i] < 0.15:
                mid = (t[i] + f[i]) / 2
                f[i], t[i] = mid - 0.075, mid + 0.075
        f = [round(v, 3) for v in f]
        t = [round(v, 3) for v in t]
        dx, dy, dz = t[0] - f[0], t[1] - f[1], t[2] - f[2]
        dims = {"north": (dx, dy), "south": (dx, dy), "east": (dz, dy), "west": (dz, dy), "up": (dx, dz), "down": (dx, dz)}
        fj = {}
        for d in DIRS:
            mat = (faces or {}).get(d, color)
            fj[d] = {"uv": m.uv(mat, *dims[d]), "texture": 0}
        el = {"name": "c", "type": "cube", "uuid": uid(), "from": f, "to": t,
              "origin": [round(v, 3) for v in (origin if origin else [(f[0] + t[0]) / 2, (f[1] + t[1]) / 2, (f[2] + t[2]) / 2])],
              "faces": fj}
        if rot:
            el["rotation"] = [round(v, 3) for v in rot]
        m.elements.append(el)
        self.children.append(el["uuid"])
        return el

    def box(self, center, size, color, rot=None, faces=None):
        c, s = center, size
        return self.cube([c[0] - s[0] / 2, c[1] - s[1] / 2, c[2] - s[2] / 2],
                         [c[0] + s[0] / 2, c[1] + s[1] / 2, c[2] + s[2] / 2], color, rot=rot, origin=center, faces=faces)

    def bone(self, name, pivot):
        b = Bone(self.model, name, pivot)
        self.children.append(b)
        return b

    # ---- анимация ----
    def key(self, channel, t, xyz, interp="linear"):
        x, y, z = xyz
        if channel == "rotation":
            x, y = -x, -y
        elif channel == "position":
            x = -x
        self.keys.append((channel, round(t, 4), [round(x, 4), round(y, 4), round(z, 4)], interp))
        return self

    def pos(self, t, xyz, interp="linear"):
        return self.key("position", t, xyz, interp)

    def rot(self, t, xyz, interp="linear"):
        return self.key("rotation", t, xyz, interp)

    def scl(self, t, s, interp="linear"):
        if not isinstance(s, (list, tuple)):
            s = (s, s, s)
        return self.key("scale", t, s, interp)

    def appear(self, t0, t1, interp="catmullrom"):
        """Появление с лёгким "пружинным" перелётом."""
        d = t1 - t0
        self.scl(0, 0, "step").scl(t0, 0).scl(t0 + d * 0.7, 1.12, interp).scl(t1, 1, interp)
        return self

    def vanish(self, t0, t1):
        self.scl(t0, 1).scl(t1, 0)
        return self

    def life(self, t_in, t_full, t_out, t_end):
        """Появиться, пожить и исчезнуть (через масштаб: у слоя мода нет прозрачности)."""
        self.scl(0, 0, "step").scl(t_in, 0).scl(t_full, 1).scl(t_out, 1).scl(t_end, 0)
        return self

    def json(self):
        return {"name": self.name, "uuid": self.uuid, "origin": self.pivot, "rotation": [0, 0, 0],
                "visibility": True, "children": [c.json() if isinstance(c, Bone) else c for c in self.children]}


class Model:
    def __init__(self, name, length, seed=1):
        self.name = name
        self.length = length
        self.elements = []
        self.tiles = {}
        self.root = Bone(self, "effect", [0, 0, 0])
        self.rng = random.Random(seed)

    def uv(self, mat, w, h):
        """Место материала в атласе 128x128 (плитки 16x16), кусок по размеру грани - пиксель к пикселю."""
        if isinstance(mat, str):
            mat = ("plain", mat)
        key = (mat[0], mat[1].upper(), round(mat[2], 2) if len(mat) > 2 else 1.0)
        if key not in self.tiles:
            if len(self.tiles) >= 64:
                key = list(self.tiles)[0]
            else:
                self.tiles[key] = MAT.make(key[0], key[1], self.rng, key[2])
        i = list(self.tiles).index(key)
        tx, ty = (i % 8) * 16, (i // 8) * 16
        full = key[0] in MAT.FULL
        sw = 16 if full else max(1, min(16, round(w)))
        sh = 16 if full else max(1, min(16, round(h)))
        ox = 0 if full else self.rng.randint(0, 16 - sw)
        oy = 0 if full else self.rng.randint(0, 16 - sh)
        return [tx + ox, ty + oy, tx + ox + sw, ty + oy + sh]

    @property
    def palette(self):
        return list(self.tiles)

    def bone(self, name, pivot):
        return self.root.bone(name, pivot)

    def bones(self):
        out = []

        def walk(b):
            out.append(b)
            for c in b.children:
                if isinstance(c, Bone):
                    walk(c)
        walk(self.root)
        return out

    def texture(self):
        img = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
        for i, key in enumerate(self.tiles):
            img.paste(self.tiles[key], ((i % 8) * 16, (i // 8) * 16))
        self.atlas = img
        buf = io.BytesIO()
        img.save(buf, "PNG", optimize=True)
        return "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode()

    def json(self):
        animators = {}
        for b in self.bones():
            if not b.keys:
                continue
            animators[b.uuid] = {"name": b.name, "type": "bone", "keyframes": [
                {"channel": ch, "data_points": [{"x": v[0], "y": v[1], "z": v[2]}], "uuid": uid(), "time": t,
                 "color": -1, "interpolation": ip} for (ch, t, v, ip) in b.keys]}
        return {
            "meta": {"format_version": "4.5", "model_format": "free", "box_uv": False},
            "name": self.name, "model_identifier": "", "visible_box": [1, 1, 0],
            "resolution": {"width": 128, "height": 128},
            "elements": self.elements,
            "outliner": [self.root.json()],
            "textures": [{"path": "", "name": "palette.png", "folder": "", "namespace": "", "id": "0",
                          "width": 128, "height": 128, "uv_width": 128, "uv_height": 128, "particle": False,
                          "render_mode": "default", "visible": True, "mode": "bitmap", "saved": True,
                          "uuid": uid(), "source": self.texture()}],
            "animations": [{"uuid": uid(), "name": "animation", "loop": "once", "override": False,
                            "length": self.length, "snapping": 24, "selected": True, "anim_time_update": "",
                            "blend_weight": "", "start_delay": "", "loop_delay": "", "animators": animators}],
        }

    def save(self, path):
        with open(path, "w") as f:
            json.dump(self.json(), f, separators=(",", ":"))


# ---------------- общие заготовки ----------------
def burst(m, n, center, colors, speed=(14, 26), up=(4, 16), size=(1.2, 2.6), t0=0.0, life=(0.9, 1.5),
          gravity=30.0, spin=360, name="p", flat=False, cone=None):
    """Разлёт кусочков из точки: каждый - своя кость, летит по параболе, крутится и исчезает."""
    r = m.rng
    out = []
    for i in range(n):
        a = r.uniform(0, math.tau)
        if cone is not None:
            a = cone + r.uniform(-0.6, 0.6)
        v = r.uniform(*speed)
        vy = r.uniform(*up)
        s = r.uniform(*size)
        col = r.choice(colors)
        b = m.bone(f"{name}{i}", center)
        dims = (s, s * 0.2, s) if flat else (s, s, s)
        b.box(center, dims, col)
        L = r.uniform(*life)
        start = t0 + r.uniform(0, 0.12)
        b.scl(0, 0, "step").scl(start, 0).scl(start + 0.05, 1)
        steps = 5
        for k in range(steps + 1):
            tt = L * k / steps
            x = math.cos(a) * v * tt
            z = math.sin(a) * v * tt
            y = vy * tt - 0.5 * gravity * tt * tt
            y = max(y, -center[1] + s / 2)
            b.pos(start + tt, (x, y, z), "catmullrom")
        sp = r.choice([-1, 1]) * spin
        b.rot(start, (0, 0, 0)).rot(start + L, (sp * r.uniform(0.3, 1), sp * r.uniform(0.3, 1), 0))
        b.scl(start + L * 0.7, 1).scl(start + L, 0)
        out.append(b)
    return out


def rise(m, n, base_r, colors, height=(18, 40), size=(0.8, 2), t0=0.0, life=(1.0, 2.0), drift=4, y0=(2, 24),
         name="r", spin=180):
    """Медленно поднимающиеся частицы (пепел, пар, искры)."""
    r = m.rng
    for i in range(n):
        a = r.uniform(0, math.tau)
        rr = r.uniform(0, base_r)
        c = [math.cos(a) * rr, r.uniform(*y0), math.sin(a) * rr]
        s = r.uniform(*size)
        b = m.bone(f"{name}{i}", c)
        b.box(c, (s, s, s), r.choice(colors))
        start = t0 + r.uniform(0, 1.0)
        L = r.uniform(*life)
        h = r.uniform(*height)
        dx, dz = r.uniform(-drift, drift), r.uniform(-drift, drift)
        b.scl(0, 0, "step").scl(start, 0).scl(start + 0.15, 1).scl(start + L * 0.75, 1).scl(start + L, 0)
        b.pos(start, (0, 0, 0)).pos(start + L, (dx, h, dz), "catmullrom")
        b.rot(start, (0, 0, 0)).rot(start + L, (r.uniform(-spin, spin), r.uniform(-spin, spin), 0))


def ring(m, center, radius, count, color, size=(2, 1, 2), name="ring"):
    """Кольцо из кубиков вокруг кости с центром center (кость можно крутить и масштабировать)."""
    b = m.bone(name, center)
    for i in range(count):
        a = math.tau * i / count
        p = [center[0] + math.cos(a) * radius, center[1], center[2] + math.sin(a) * radius]
        b.box(p, size, color, rot=[0, -math.degrees(a), 0])
    return b


def shockwave(m, center, color, t0, t1, r_end=24, name="wave"):
    b = ring(m, center, 4, 20, color, size=(2.2, 0.6, 1), name=name)
    k = r_end / 4
    b.scl(0, 0, "step").scl(t0, 0).scl(t0 + 0.02, (1, 1, 1)).scl(t1 * 0.999, (k, 1, k)).scl(t1, 0)
    return b


def humanoid(parent, color, head=None, x=0, scale=1.0, name="body", face="face", legs=None, cloth="cloth"):
    """Силуэт жертвы (8x32 пикселя) - для призраков, голограмм, копий. Лицо смотрит на игрока (-Z)."""
    s = scale
    b = parent.bone(name, [x, 0, 0])
    head = head or color
    hm = head if isinstance(head, tuple) else ("cloth", head)
    cm = color if isinstance(color, tuple) else (cloth, color)
    lm = legs if legs else cm
    if isinstance(lm, str):
        lm = (cloth, lm)
    fm = (face, hm[1]) if face else hm
    b.box([x, 28 * s, 0], [8 * s, 8 * s, 8 * s], hm, faces={"north": fm})
    b.box([x, 18 * s, 0], [8 * s, 12 * s, 4 * s], cm)
    b.box([x - 6 * s, 18 * s, 0], [4 * s, 12 * s, 4 * s], cm)
    b.box([x + 6 * s, 18 * s, 0], [4 * s, 12 * s, 4 * s], cm)
    b.box([x - 2 * s, 6 * s, 0], [4 * s, 12 * s, 4 * s], lm)
    b.box([x + 2 * s, 6 * s, 0], [4 * s, 12 * s, 4 * s], lm)
    return b


def blob(bone, c, size, mat, rot=None):
    """Скруглённое тело из трёх пересекающихся брусков (как "круглые" детали у мобов)."""
    w, h, d = size if isinstance(size, (list, tuple)) else (size, size, size)
    bone.box(c, [w, h * 0.62, d * 0.62], mat, rot=rot)
    bone.box(c, [w * 0.62, h, d * 0.62], mat, rot=rot)
    bone.box(c, [w * 0.62, h * 0.62, d], mat, rot=rot)
    return bone


FONT = {  # 3x5 пиксельный шрифт
    "A": ["010", "101", "111", "101", "101"], "E": ["111", "100", "110", "100", "111"],
    "G": ["011", "100", "101", "101", "011"], "K": ["101", "110", "100", "110", "101"],
    "M": ["101", "111", "111", "101", "101"], "O": ["111", "101", "101", "101", "111"],
    "R": ["110", "101", "110", "101", "101"], "V": ["101", "101", "101", "101", "010"],
    "!": ["1", "1", "1", "0", "1"], " ": ["0", "0", "0", "0", "0"],
}


def text(parent, s, center, px, color, name="text", depth=1.0):
    """Надпись из кубиков, читается со стороны игрока (-Z): буквы идут по -X."""
    widths = [len(FONT[ch][0]) for ch in s]
    total = sum(w + 1 for w in widths) - 1
    b = parent.bone(name, center)
    x0 = center[0] + total * px / 2
    cx = 0
    for ch, w in zip(s, widths):
        rows = FONT[ch]
        for ry, row in enumerate(rows):
            for rx, bit in enumerate(row):
                if bit == "1":
                    x = x0 - (cx + rx + 0.5) * px
                    y = center[1] + (2 - ry) * px
                    b.box([x, y, center[2]], [px * 0.95, px * 0.95, depth], color)
        cx += w + 1
    return b
