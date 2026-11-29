"""Skleja klatki z runClientGameTest -Dobsi.demo=true w MP4. Użycie: python3 tools/make_video.py <dir> <out.mp4>"""
import os, re, subprocess, sys, tempfile
from PIL import Image, ImageDraw, ImageFont
src, out = sys.argv[1], sys.argv[2]
font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 30)
small = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", 24)
frames = sorted((f for f in os.listdir(src) if f.endswith(".png")), key=lambda f: int(f.split("_")[0]))
tmp = tempfile.mkdtemp(); lines = []
for i, f in enumerate(frames):
    im = Image.open(os.path.join(src, f)).convert("RGB").resize((1280, 720), Image.NEAREST)
    c = Image.new("RGB", (1280, 820), (20, 16, 28)); c.paste(im, (0, 0))
    d = ImageDraw.Draw(c)
    d.rectangle([0, 720, 1280, 724], fill=(122, 63, 191))
    d.text((24, 738), "ObsiFarm — /home → portal → rozbij ramę → /home → skrzynki", font=font, fill=(255, 255, 255))
    d.text((24, 782), "prawdziwy Minecraft 1.21.11 · 1 klatka = 1 s gry (przyspieszone 4×) · stan bota w ramce po prawej", font=small, fill=(190, 170, 220))
    p = os.path.join(tmp, f"{i:04d}.png"); c.save(p)
    lines.append(f"file '{p}'\nduration 0.25\n")
lines.append(f"file '{p}'\n")
open(os.path.join(tmp, "l.txt"), "w").write("".join(lines))
subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-f", "concat", "-safe", "0", "-i", os.path.join(tmp, "l.txt"),
                "-vf", "fps=30,format=yuv420p", "-c:v", "libx264", "-crf", "23", "-movflags", "+faststart", out], check=True)
print(out, len(frames))
