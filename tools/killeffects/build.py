import os, sys, json
from bblib import Model
from effects3 import EFFECTS
from preview import render
from PIL import Image, ImageDraw
OUT = "/home/claude/src/over-visuals/src/main/resources/assets/overvisuals/effects"
os.makedirs(OUT, exist_ok=True)
ids = [l.split('"')[1] for l in open("/home/claude/src/over-visuals/src/main/java/dev/overvisuals/visual/NewAnims.java") if l.strip().startswith('reg("')]
missing = [i for i in ids if i not in EFFECTS]
print("missing", missing, "count", len(EFFECTS))
cells = []
for n, id in enumerate(ids):
    f, L = EFFECTS[id]
    m = Model(id, L, seed=hash(id) % 10000)
    f(m)
    p = f"{OUT}/{id}.bbmodel"; m.save(p)
    js = json.load(open(p))
    print(id, len(m.elements), "cubes", len(m.palette), "colors", os.path.getsize(p)//1024, "KB")
    if "--sheet" in sys.argv:
        im = render(js, L * float(os.environ.get("T", "0.4")), size=200)
        ImageDraw.Draw(im).text((4, 4), id, fill=(255, 255, 255))
        cells.append(im)
if cells:
    W = 8; H = (len(cells) + W - 1) // W
    sheet = Image.new("RGB", (200 * W, 200 * H))
    for i, c in enumerate(cells): sheet.paste(c, ((i % W) * 200, (i // W) * 200))
    sheet.save(os.environ.get("OUTP", "/tmp/sheet.png"))
