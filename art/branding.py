"""Render a window-and-sun browser identity for the app and TV launcher."""
import math
import os
import xml.etree.ElementTree as xml
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

RES = Path('app/src/main/res')
LZ = Image.Resampling.LANCZOS


def browser_mark():
    """A compact browser window framing a rising sun over layered ridges."""
    size = 1000
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))

    # A restrained halo lends the teal edge a little separation on TV screens.
    halo = Image.new('RGBA', img.size)
    ImageDraw.Draw(halo).rounded_rectangle(
        (126, 133, 874, 867), radius=144, outline=(57, 225, 202, 92), width=73
    )
    img.alpha_composite(halo.filter(ImageFilter.GaussianBlur(42)))

    d = ImageDraw.Draw(img)
    d.rounded_rectangle(
        (144, 143, 856, 857), radius=137,
        fill='#102f49', outline='#5ee3cd', width=34
    )
    # Browser chrome and familiar controls remain clear at 32 dp.
    d.line((173, 337, 827, 337), fill='#2d5b70', width=9)
    d.ellipse((221, 222, 271, 272), fill='#8ce8d5')
    d.ellipse((292, 222, 342, 272), fill='#ffce80')
    d.ellipse((363, 222, 413, 272), fill='#90b8d3')

    viewport = Image.new('RGBA', img.size)
    v = ImageDraw.Draw(viewport)
    v.rounded_rectangle((198, 367, 802, 799), radius=76, fill='#154561')

    # A warm dawn sits behind three broad, cool-toned mountain silhouettes.
    glow = Image.new('RGBA', img.size)
    gd = ImageDraw.Draw(glow)
    gd.ellipse((382, 430, 618, 666), fill=(255, 187, 103, 102))
    glow = glow.filter(ImageFilter.GaussianBlur(42))
    viewport.alpha_composite(glow)
    v = ImageDraw.Draw(viewport)
    v.ellipse((421, 458, 579, 616), fill='#ffd285')
    v.polygon([(191, 725), (365, 527), (480, 655), (598, 535), (807, 735), (807, 804), (191, 804)], fill='#378b9a')
    v.polygon([(192, 743), (424, 589), (515, 657), (641, 557), (806, 699), (806, 804), (192, 804)], fill='#52b9ad')
    v.polygon([(192, 763), (367, 666), (474, 711), (582, 655), (806, 753), (806, 804), (192, 804)], fill='#80dfc3')
    # Mask scenery to the rounded viewport before compositing it into the frame.
    viewport_mask = Image.new('L', img.size)
    ImageDraw.Draw(viewport_mask).rounded_rectangle((198, 367, 802, 799), radius=76, fill=255)
    img.alpha_composite(Image.composite(viewport, Image.new('RGBA', img.size), viewport_mask))
    return img


def render():
    app_name = xml.parse(RES / 'values' / 'brand.xml').find("string[@name='app_name']").text
    out = Path('build')
    out.mkdir(exist_ok=True)
    mark = browser_mark()
    mark.resize((160, 160), LZ).save(RES / 'drawable-nodpi' / 'mark.png', optimize=True)

    # Adaptive foreground uses the Android 8+ central 66 dp safe area.
    modern = RES / 'drawable-xxxhdpi'
    modern.mkdir(exist_ok=True)
    foreground = Image.new('RGBA', (432, 432))
    foreground.alpha_composite(mark.resize((324, 324), LZ), (54, 54))
    foreground.save(modern / 'wxllq_browser.png', optimize=True)

    # Give older launchers the same high-contrast square artwork.
    y, x = np.mgrid[0:1024, 0:1024] / 1023
    sky = np.array([7, 23, 48]) + (1-y)[..., None] * [3, 25, 33]
    sky += np.exp(-((x-.10)**2 + (y-.08)**2) / .38)[..., None] * [5, 28, 30]
    sky += np.exp(-((x-.90)**2 + (y-.95)**2) / .32)[..., None] * [3, 16, 28]
    tile = Image.fromarray(sky.astype('uint8')).convert('RGBA')
    mask = Image.new('L', tile.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 1023, 1023), radius=234, fill=255)
    tile.putalpha(mask)
    tile.alpha_composite(mark.resize((882, 882), LZ), (71, 71))
    tile.resize((512, 512), LZ).save(out / 'WuXie-Icon.png', optimize=True)
    tile.resize((144, 144), LZ).save(RES / 'drawable-xhdpi' / 'launcher.png', optimize=True)

    # A TV banner includes a legible title for launchers that hide app labels.
    bg = Image.open(RES / 'drawable-nodpi' / 'dusk.jpg').convert('RGB').resize((1280, 720), LZ)
    bg = Image.blend(bg, Image.new('RGB', bg.size, (4, 19, 44)), .40).convert('RGBA')
    bg.alpha_composite(mark.resize((306, 306), LZ), (487, 86))
    font = ImageFont.truetype(os.environ.get('CJK_FONT', '/system/fonts/NotoSansCJK-Regular.ttc'), 110, index=2)
    shadow = Image.new('RGBA', bg.size)
    ImageDraw.Draw(shadow).text((640, 508), app_name, font=font, fill=(2, 13, 28, 232), anchor='mm', stroke_width=7)
    bg.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(16)))
    ImageDraw.Draw(bg).text((640, 500), app_name, font=font, fill='white', anchor='mm', stroke_width=3)
    bg.convert('RGB').resize((320, 180), LZ).save(RES / 'drawable-xhdpi' / 'banner.png', optimize=True)
    bg.convert('RGB').save(out / 'WuXie-TV-Banner.png', optimize=True)


if __name__ == '__main__':
    render()
