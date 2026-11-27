"""Organize supplied artwork and generate cropped, optimized website assets.

Run from any directory: python scripts/prepare-home-assets.py
Source artwork is preserved, with descriptive names, in frontend/img/originals/home.
"""
from pathlib import Path
import json
import shutil
from PIL import Image, ImageChops, ImageOps

ROOT = Path(__file__).resolve().parent.parent
IMAGES = ROOT / 'frontend' / 'img'
SOURCE = ROOT / '图片' / '图片'
ARTWORK = [
    ('1轮播图/d4ca41b020ec791b3fe69a6a199a34ee.jpg', 'banners/imagination', None),
    ('2资讯/e7800fea406c2834c7b3c72f101fbaeb.jpg', 'news/hot-topics', 'white'),
    ('3课程服务/图一_画板 1.png', 'courses/artificial-intelligence', 'alpha'),
    ('3课程服务/图二_画板 1.png', 'courses/creative-programming', 'alpha'),
    ('3课程服务/图三_画板 1.png', 'courses/robotics', 'alpha'),
    ('3课程服务/图四_画板 1.png', 'courses/creative-design', 'alpha'),
    ('3课程服务/图五_画板 1.png', 'courses/open-classes', 'alpha'),
    ('4产品服务/1_画板 1.png', 'products/debugging', 'alpha'),
    ('4产品服务/2_画板 1.png', 'products/key-concepts', 'alpha'),
    ('4产品服务/3_画板 1.png', 'products/project-walkthrough', 'alpha'),
    ('4产品服务/4_画板 1.png', 'products/code-optimization', 'alpha'),
    ('5赛事中心/1_画板 1.png', 'competitions/growth-support', 'alpha'),
    ('5赛事中心/2_画板 1.png', 'competitions/services', 'alpha'),
    ('5赛事中心/3_画板 1.png', 'competitions/talents', 'alpha'),
    ('5赛事中心/4_画板 1.png', 'competitions/planning', 'alpha'),
    ('5赛事中心/5_画板 1.png', 'competitions/exams', 'alpha'),
    ('6教师培养/706b96dd97d56c00f5ab92919b935515.png', 'teachers/policy-study', 'alpha'),
    ('6教师培养/82191202831e002ec4df8442056c6896.png', 'teachers/course-teaching', 'alpha'),
    ('6教师培养/61c7ac19fb5a182921bdfeb9f1b85139.png', 'teachers/virtual-research', 'alpha'),
    ('6教师培养/f5bbc0974c05437107e34c2aef345e84.png', 'teachers/teacher-certification', 'alpha'),
    ('logo/aa1010c4cb4d0abf3c91cdacf0b3454f.png', 'brand/huichuang-logo', 'alpha'),
]


def save_webp(image, output, size, quality=90):
    output.parent.mkdir(parents=True, exist_ok=True)
    image.thumbnail(size, Image.LANCZOS)
    image.save(output, 'WEBP', quality=quality, method=6)


def main():
    manifest = []
    for source_name, target, crop in ARTWORK:
        source = SOURCE / source_name
        original = IMAGES / 'originals' / 'home' / f'{target}{source.suffix}'
        original.parent.mkdir(parents=True, exist_ok=True)
        if source.exists():
            shutil.copy2(source, original)
        with Image.open(original) as raw:
            image = ImageOps.exif_transpose(raw)
            box = None
            if crop == 'alpha':
                box = image.getbbox()
            elif crop == 'white':
                diff = ImageChops.difference(image.convert('RGB'), Image.new('RGB', image.size, 'white'))
                box = diff.point(lambda v: 255 if v > 30 else 0).getbbox()
            if box:
                image = image.crop(box)
            # Match the four equal product headers in the reference; the third
            # supplied header has extra translucent shadow below the blue face.
            if target == 'products/project-walkthrough':
                image = image.crop((0, 47, image.width, 1758))
            max_size = (1920, 1000) if target.startswith('banners/') else (900, 1200)
            save_webp(image, IMAGES / f'{target}.webp', max_size)
            if target == 'brand/huichuang-logo':
                icon = image.crop((0, 0, round(image.width * .47), image.height))
                icon.thumbnail((64, 64), Image.LANCZOS)
                favicon = Image.new('RGBA', (64, 64), (255, 255, 255, 0))
                favicon.paste(icon, ((64 - icon.width) // 2, (64 - icon.height) // 2))
                favicon.save(IMAGES / 'brand/favicon.png')
            manifest.append({'source': source_name, 'original': str(original.relative_to(IMAGES)).replace('\\', '/'),
                             'web': f'{target}.webp', 'crop': box, 'size': list(image.size)})

    # Archive existing photography under descriptive names and update consumers.
    photos = {'DSC_2630': 'pink-blossoms', 'DSC_2744': 'spring-branches',
              'DSC_0830': 'night-bookshop', 'DSC_4070': 'portal-landscape'}
    for stem, name in photos.items():
        for suffix in ('.jpg', '.JPG', '.webp'):
            old = IMAGES / f'{stem}{suffix}'
            if old.exists():
                folder = 'banners/archive' if suffix == '.webp' else 'originals/photography'
                dest = IMAGES / folder / f'{name}{suffix.lower()}'
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.move(str(old), str(dest))
    # The landscape original used to live outside img.
    old = ROOT / 'frontend' / 'DSC_4070.jpg'
    if old.exists():
        dest = IMAGES / 'originals/photography/portal-landscape.jpg'
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.move(str(old), str(dest))
    for name in ('classroom', 'digital-learning', 'engineering', 'laboratory', 'university', 'seminar'):
        old = IMAGES / f'{name}.jpg'
        if old.exists():
            dest = IMAGES / 'photography' / old.name
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.move(str(old), str(dest))

    # Reuse the supplied banner illustration for the large footer background.
    with Image.open(IMAGES / 'originals/home/banners/imagination.jpg') as raw:
        image = raw.crop((1480, 0, raw.width, raw.height)).convert('RGBA')
        # Flood only the exterior sky: preserve the blue parts inside the book.
        mask = Image.new('L', image.size, 0)
        pixels, alpha = image.load(), mask.load()
        for y in range(image.height):
            for x in range(image.width):
                r, g, b, _ = pixels[x, y]
                if b > 210 and 130 < r < 200 and g > 170:
                    alpha[x, y] = 255
        # Connected-component flood uses a sentinel so interior colors stay intact.
        connected = mask.convert('RGB')
        from PIL.ImageDraw import floodfill
        floodfill(connected, (0, 0), (255, 0, 0), thresh=0)
        cp = connected.load()
        for y in range(image.height):
            for x in range(image.width):
                # Preserve the illustration's blue plinth. Its color resembles
                # the sky, but removing it creates holes underneath the people.
                plinth = 58 <= x < 1654 and 940 <= y < 1018
                if cp[x, y] == (255, 0, 0) and not plinth:
                    pixels[x, y] = (255, 255, 255, 0)
        from PIL import ImageFilter
        image.putalpha(image.getchannel('A').filter(ImageFilter.GaussianBlur(.65)))
        save_webp(image, IMAGES / 'backgrounds/learning-illustration.webp', (1780, 1080), 90)

    reference = ROOT / 'artifacts/design-reference.jpg'
    if reference.exists():
        # This is the actual QR provided in the design, not an invented code.
        with Image.open(reference) as raw:
            qr = raw.crop((700, 5280, 860, 5440)).convert('L').point(lambda v: 255 if v > 140 else 0)
            qr.save(IMAGES / 'brand/follow-qr.png')
    (IMAGES / 'asset-manifest.json').write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(f'Prepared {len(manifest)} supplied assets; originals preserved and photography organized.')


if __name__ == '__main__':
    main()
