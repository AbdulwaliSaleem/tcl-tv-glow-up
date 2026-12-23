"""Crops the photos in downloads/ to 1280x720, sharpens them, and writes theme/wallpapers plus a check sheet.
Needs Pillow (pip install pillow). Run get_photos.py first, or put your own photos in downloads/ and edit P."""
import os
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC, OUT = os.path.join(ROOT, "downloads"), os.path.join(ROOT, "theme", "wallpapers")
# name: (left, top, width) of the 16:9 window as fractions of the photo's width; caption
P = {"01-ronaldo-ballon-dor": ((0.215, 0.0, 0.785), "Ronaldo, Ballon d'Or"),
     "03-salah-super-cup": ((0.0, 0.03, 1.0), "Salah, UEFA Super Cup"),
     "04-maradona-1986": ((0.0, 0.0, 1.0), "Maradona, World Cup 1986"),
     "05-liverpool-parade": ((0.0, 0.1, 1.0), "Liverpool, champions 2025"),
     "06-mbappe-world-cup": ((0.0, 0.03, 1.0), "Mbappé, World Cup 2018"),
     "07-messi-2026-final": ((0.0, 0.05, 1.0), "Messi, 2026 final"),
     "08-pele-1970": ((0.0, 0.0, 1.0), "Pelé, World Cup 1970"),
     "09-van-dijk-premier-league": ((0.1, 0.1, 0.8), "Van Dijk, Premier League 2025"),
     "10-france-2018": ((0.0, 0.04, 1.0), "France, World Cup 2018")}
os.makedirs(OUT, exist_ok=True)
thumbs, caps = [], []
for n, ((l, t, w), cap) in P.items():
    f = os.path.join(SRC, n + ".jpg")
    if not os.path.exists(f): print("not in downloads/:", n); continue
    im = Image.open(f).convert("RGB"); W, H = im.size
    cw = w * W; ch = cw * 9 / 16; x, y = l * W, min(t * W, H - ch); assert ch <= H + 1 and x + cw <= W + 1, (n, W, H)
    im = im.resize((1280, 720), Image.LANCZOS, box=(x, max(0, y), x + cw, min(H, y + ch)))
    im = im.filter(ImageFilter.UnsharpMask(radius=1.1, percent=70 if cw >= 1900 else 95, threshold=2))   # crisp edges at the TV's own pixels
    im = ImageEnhance.Contrast(im).enhance(1.04)   # the launcher adds the light or dark shading itself (DisplayMode.java)
    o = os.path.join(OUT, n + ".jpg"); im.save(o, quality=95, subsampling=0, optimize=True, progressive=False); caps.append(f"{n}.jpg\t{cap}")
    print(n, "from %d px wide," % cw, os.path.getsize(o) // 1024, "KB")
    d = ImageDraw.Draw(im); d.rounded_rectangle((77, 483, 1203, 645), 50, outline="white", width=3); d.rectangle((80, 38, 598, 130), outline="yellow", width=3)
    d.rectangle((1011, 78, 1205, 134), outline="yellow", width=3); d.rectangle((940, 183, 1197, 206), outline="cyan", width=3); thumbs.append(im.resize((640, 360)))
open(os.path.join(OUT, "captions.txt"), "w", encoding="utf-8", newline="\n").write("\n".join(caps) + "\n")
sheet = Image.new("RGB", (1290, 370 * ((len(thumbs) + 1) // 2)))
for i, t in enumerate(thumbs): sheet.paste(t, (650 * (i % 2), 370 * (i // 2)))
sheet.save(os.path.join(SRC, "check-sheet.jpg"), quality=80)
