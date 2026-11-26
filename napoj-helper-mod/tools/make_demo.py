"""Skleja klatki z runClientGameTest -Dnapoj.demo=true w film MP4 z napisami.
Użycie: python3 tools/make_demo.py <katalog_screenshotów> <wyjście.mp4>"""
import os, re, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFont

CAPTIONS = {
    "s01": ("1/11", "Wchodzisz do strefy — HUD pokazuje najbliższe eventy"),
    "s02": ("1/11", "Klawisz I — start licznika Twoich 30 minut"),
    "s03": ("2/11", "Palety (entity) pojawiają się — mod sam je wykrywa"),
    "s04": ("3/11", "Obracasz się — strzałka pokazuje, gdzie iść"),
    "s05": ("3/11", "Idziesz do najbliższej palety — dystans maleje"),
    "s06": ("4/11", "Ktoś zebrał paletę — znika, mod liczy czas do powrotu"),
    "s07": ("4/11", "Paleta wróciła — mod zmierzył czas odnowienia"),
    "s08": ("5/11", "Scoreboard serwera — napoje i lama czytane same"),
    "s09": ("6/11", "Minutę przed eventem: alert na czacie + dźwięk"),
    "s10": ("7/11", "Klawisz H — ustawienia HUD"),
    "s11": ("7/11", "Przeciągasz HUD myszką w inne miejsce"),
    "s12": ("7/11", "Zmniejszasz skalę"),
    "s13": ("7/11", "Tryb kompaktowy — mały HUD"),
    "s14": ("8/11", "Tak wygląda w grze po zmianach"),
    "s15": ("9/11", "/napoj skanuj — gdy paleta nie wykryje się sama"),
    "s16": ("10/11", "/napoj event — Twoje eventy i ich godziny"),
    "s17": ("10/11", "/napoj plan — kiedy wpisać kod (puszki + boss)"),
    "s18": ("11/11", "/napoj budzet 20 — ile napojów za 20 zł"),
    "s19": ("11/11", "Gotowe!"),
}
DUR = {"s04": 0.35, "s05": 0.45, "s03": 0.9, "s15": 1.4, "s16": 1.4, "s17": 1.6, "s18": 1.6}

src, out = sys.argv[1], sys.argv[2]
font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 34)
small = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 26)
frames = sorted(f for f in os.listdir(src) if re.match(r"\d+_s\d\d_", f))
tmp = tempfile.mkdtemp()
lines = []
for i, f in enumerate(frames):
    scene = f.split("_")[1]
    step, cap = CAPTIONS.get(scene, ("", ""))
    im = Image.open(os.path.join(src, f)).convert("RGB")
    im = im.resize((1280, 720), Image.NEAREST)
    canvas = Image.new("RGB", (1280, 820), (20, 20, 28))
    canvas.paste(im, (0, 0))
    d = ImageDraw.Draw(canvas)
    d.rectangle([0, 720, 1280, 724], fill=(255, 170, 0))
    d.text((24, 750), cap, font=font, fill=(255, 255, 255))
    d.text((1256, 755), step, font=small, fill=(255, 170, 0), anchor="ra")
    p = os.path.join(tmp, f"{i:04d}.png")
    canvas.save(p)
    lines.append(f"file '{p}'\nduration {DUR.get(scene, 0.7)}\n")
lines.append(f"file '{p}'\n")
lst = os.path.join(tmp, "list.txt")
open(lst, "w").write("".join(lines))
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", lst,
                "-vf", "fps=30,format=yuv420p", "-c:v", "libx264", "-crf", "23", "-movflags", "+faststart", out], check=True)
print(out, len(frames), "klatek")
