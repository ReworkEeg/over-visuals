import json, sys, os
from preview import render
from PIL import Image, ImageDraw
R="/home/claude/src/over-visuals/src/main/resources/assets/overvisuals/effects"
ids=sys.argv[2].split(",")
frac=float(sys.argv[3]) if len(sys.argv)>3 else 0.4
cells=[]
for id in ids:
    m=json.load(open(f"{R}/{id}.bbmodel")); L=m["animations"][0]["length"]
    im=render(m, L*frac, size=320, cam=(0.8,1.5,3.0), target=(0,1.0,0)); ImageDraw.Draw(im).text((4,4),id,fill=(255,255,255)); cells.append(im)
W=4; H=(len(cells)+W-1)//W
s=Image.new("RGB",(320*W,320*H))
for i,c in enumerate(cells): s.paste(c,((i%W)*320,(i//W)*320))
s.save(sys.argv[1])
