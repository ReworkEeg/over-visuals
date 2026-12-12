"""Отрисовка .bbmodel по тем же правилам, что BBModel.java (проверка генератора)."""
import json, math, sys
import numpy as np
from PIL import Image, ImageDraw
import base64, io


def T(x, y, z):
    m = np.eye(4); m[:3, 3] = [x, y, z]; return m


def S(x, y, z):
    return np.diag([x, y, z, 1.0])


def R(axis, deg):
    a = math.radians(deg); c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    if axis == 0: m[1, 1], m[1, 2], m[2, 1], m[2, 2] = c, -s, s, c
    if axis == 1: m[0, 0], m[0, 2], m[2, 0], m[2, 2] = c, s, -s, c
    if axis == 2: m[0, 0], m[0, 1], m[1, 0], m[1, 1] = c, -s, s, c
    return m


def interp(keys, t):
    if t <= keys[0][0]: return keys[0][1]
    if t >= keys[-1][0]: return keys[-1][1]
    i = 0
    while i + 1 < len(keys) and keys[i + 1][0] < t: i += 1
    a, b = keys[i], keys[i + 1]
    k = (t - a[0]) / max(1e-6, b[0] - a[0])
    if a[2] == "step": return a[1]
    if a[2] == "catmullrom" or b[2] == "catmullrom":
        p0 = keys[max(0, i - 1)][1]; p3 = keys[min(len(keys) - 1, i + 2)][1]
        k2, k3 = k * k, k * k * k
        return [0.5 * (2 * a[1][c] + (-p0[c] + b[1][c]) * k + (2 * p0[c] - 5 * a[1][c] + 4 * b[1][c] - p3[c]) * k2
                       + (-p0[c] + 3 * a[1][c] - 3 * b[1][c] + p3[c]) * k3) for c in range(3)]
    return [a[1][c] + (b[1][c] - a[1][c]) * k for c in range(3)]


def quads(model, t):
    els = {e["uuid"]: e for e in model["elements"]}
    
    anim = model["animations"][0]
    tracks = {}
    for bu, an in anim["animators"].items():
        for kf in an["keyframes"]:
            dp = kf["data_points"][0]
            tracks.setdefault((bu, kf["channel"]), []).append((kf["time"], [dp["x"], dp["y"], dp["z"]], kf["interpolation"]))
    for v in tracks.values(): v.sort(key=lambda k: k[0])
    out = []

    def bone(node, parent):
        off = [0, 0, 0, 0, 0, 0, 1, 1, 1]
        u = node["uuid"]
        for ch, at, rest in (("rotation", 0, 0), ("position", 3, 0), ("scale", 6, 1)):
            if (u, ch) in tracks:
                v = interp(tracks[(u, ch)], t)
                for k in range(3): off[at + k] += v[k] - rest
        o, r = node["origin"], node.get("rotation", [0, 0, 0])
        m = parent @ T(o[0] - off[3], o[1] + off[4], o[2] + off[5]) @ R(2, r[2] + off[2]) @ R(1, r[1] - off[1]) \
            @ R(0, r[0] - off[0]) @ S(off[6], off[7], off[8]) @ T(-o[0], -o[1], -o[2])
        for c in node["children"]:
            if isinstance(c, str):
                e = els[c]; co = e["origin"]; cr = e.get("rotation", [0, 0, 0])
                cm = m @ T(*co) @ R(2, cr[2]) @ R(1, cr[1]) @ R(0, cr[0]) @ T(-co[0], -co[1], -co[2])
                f, to = e["from"], e["to"]
                x1, y1, z1 = f; x2, y2, z2 = to
                corners = {
                    "north": [(x2, y2, z1), (x1, y2, z1), (x1, y1, z1), (x2, y1, z1)],
                    "east": [(x2, y2, z2), (x2, y2, z1), (x2, y1, z1), (x2, y1, z2)],
                    "south": [(x1, y2, z2), (x2, y2, z2), (x2, y1, z2), (x1, y1, z2)],
                    "west": [(x1, y2, z1), (x1, y2, z2), (x1, y1, z2), (x1, y1, z1)],
                    "up": [(x1, y2, z1), (x2, y2, z1), (x2, y2, z2), (x1, y2, z2)],
                    "down": [(x1, y1, z2), (x2, y1, z2), (x2, y1, z1), (x1, y1, z1)]}
                for d, cs in corners.items():
                    W = [(cm @ np.array([*p, 1.0]))[:3] for p in cs]
                    out.append((W, e["faces"][d]["uv"]))
            else:
                bone(c, m)

    # как BBRender.draw: поворот на 180° (модель смотрит в -Z), 1/16 блока
    world = R(1, 180) @ S(1 / 16, 1 / 16, 1 / 16)
    for n in model["outliner"]: bone(n, world)
    return out


def render(model, t, size=240, cam=(0.0, 1.6, 4.2), target=(0, 1.0, 0)):
    img = Image.new("RGB", (size, size), (34, 38, 46))
    d = ImageDraw.Draw(img)
    # пол
    cam = np.array(cam); tgt = np.array(target)
    f = tgt - cam; f /= np.linalg.norm(f)
    r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r)
    u = np.cross(r, f)
    light = np.array([0.4, 0.9, 0.3]); light /= np.linalg.norm(light)

    def proj(p):
        v = p - cam
        z = v @ f
        if z < 0.05: return None
        return (size / 2 + (v @ r) / z * size * 0.9, size / 2 - (v @ u) / z * size * 0.9, z)

    for gx in range(-4, 5):
        for gz in range(-4, 5):
            pts = [proj(np.array([gx + a, 0, gz + b])) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))]
            if all(pts):
                c = (48, 56, 52) if (gx + gz) % 2 else (56, 64, 60)
                d.polygon([(p[0], p[1]) for p in pts], fill=c)
    faces = []
    atlas = Image.open(io.BytesIO(base64.b64decode(model["textures"][0]["source"].split(",")[1]))).convert("RGBA")
    for q, uv in quads(model, t):
        q = [np.array(p) for p in q]
        n = np.cross(q[1] - q[0], q[3] - q[0])
        if np.linalg.norm(n) < 1e-9: continue
        n /= np.linalg.norm(n)
        if n @ (sum(q) / 4 - cam) > 0: n = -n
        k = 0.55 + 0.45 * max(0, n @ light)
        nu = max(1, min(16, int(round(uv[2] - uv[0])))); nv = max(1, min(16, int(round(uv[3] - uv[1]))))
        # грубее для мелких граней на экране
        P0 = proj(q[0]); P2 = proj(q[2])
        if not P0 or not P2: continue
        if math.dist(P0[:2], P2[:2]) < 14: nu = nv = 1
        for iv in range(nv):
            for iu in range(nu):
                a0, a1, b0, b1 = iu / nu, (iu + 1) / nu, iv / nv, (iv + 1) / nv
                def at(a, b):
                    top = q[0] + (q[1] - q[0]) * a; bot = q[3] + (q[2] - q[3]) * a
                    return top + (bot - top) * b
                pts = [proj(at(a0, b0)), proj(at(a1, b0)), proj(at(a1, b1)), proj(at(a0, b1))]
                if not all(pts): continue
                tx = min(127, int(uv[0] + (iu + 0.5) * (uv[2] - uv[0]) / nu)); ty = min(127, int(uv[1] + (iv + 0.5) * (uv[3] - uv[1]) / nv))
                col = atlas.getpixel((tx, ty))
                faces.append((sum(p[2] for p in pts) / 4, [(p[0], p[1]) for p in pts], tuple(int(c * k) for c in col[:3]) + (col[3],)))
    d2 = ImageDraw.Draw(img, "RGBA")
    opaque = sorted([f for f in faces if f[2][3] >= 245], key=lambda x: -x[0])
    glass = sorted([f for f in faces if 8 < f[2][3] < 245], key=lambda x: -x[0])
    for _, pts, c in opaque: d.polygon(pts, fill=c[:3])
    for _, pts, c in glass: d2.polygon(pts, fill=c)
    return img


if __name__ == "__main__":
    m = json.load(open(sys.argv[1]))
    L = m["animations"][0]["length"]
    frames = [render(m, L * k) for k in (0.1, 0.3, 0.5, 0.75)]
    sheet = Image.new("RGB", (240 * 4, 240))
    for i, fr in enumerate(frames): sheet.paste(fr, (240 * i, 0))
    sheet.save(sys.argv[2])
