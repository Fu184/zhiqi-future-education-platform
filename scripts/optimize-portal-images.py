"""Regenerate archived portal photos from descriptively named originals."""
from pathlib import Path
from PIL import Image, ImageOps

IMAGES = Path(__file__).resolve().parent.parent / 'frontend' / 'img'
NAMES = ['pink-blossoms', 'spring-branches', 'night-bookshop', 'portal-landscape']

if __name__ == '__main__':
    for name in NAMES:
        source = IMAGES / 'originals' / 'photography' / f'{name}.jpg'
        output = IMAGES / 'banners' / 'archive' / f'{name}.webp'
        output.parent.mkdir(parents=True, exist_ok=True)
        with Image.open(source) as original:
            image = ImageOps.exif_transpose(original).convert('RGB')
            image.thumbnail((1920, 1440), Image.LANCZOS)
            image.save(output, 'WEBP', quality=84, method=6)
        print(f'{name}: {source.stat().st_size} -> {output.stat().st_size} bytes')
