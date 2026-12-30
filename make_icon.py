#!/usr/bin/env python3
import os
from PIL import Image, ImageDraw, ImageFont

PNG_DIR = "/data/user/0/ai.antigem/files/home/projects/DroidStudio/res"
density_dirs = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}

def text_size_for(size):
    return max(14, int(size * 0.62))

def make_icon(path, size):
    os.makedirs(path, exist_ok=True)
    img = Image.new("RGBA", (size, size), (47, 54, 64, 255))  # dark slate bg
    draw = ImageDraw.Draw(img)
    # rounded rect
    radius = int(size * 0.18)
    draw.rounded_rectangle([0, 0, size-1, size-1], radius=radius, fill=(0, 122, 204, 255))
    # letter DS
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", text_size_for(size))
    except Exception:
        font = ImageFont.load_default()
    bbox = draw.textbbox((0, 0), "DS", font=font)
    tw = bbox[2] - bbox[0]
    th = bbox[3] - bbox[1]
    draw.text(((size - tw) / 2 - bbox[0], (size - th) / 2 - bbox[1]), "DS", font=font, fill=(255, 255, 255, 255))
    img.save(os.path.join(path, "ic_launcher.png"))
    img.save(os.path.join(path, "ic_launcher_round.png"))

for d, s in density_dirs.items():
    make_icon(os.path.join(PNG_DIR, d), s)
    print(d, s)
print("done")
