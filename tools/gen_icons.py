#!/usr/bin/env python3
"""Значки «Розкладу» в кольорах акцентів (як у Malachite): ic_launcher_<колір> + рядки для маніфесту."""
import colorsys, os
ROOT = os.path.join(os.path.dirname(__file__), '..', 'app', 'src', 'main', 'res')
ACCENTS = {  # назва alias → колір акценту (як Accent у data/Settings.kt)
    'malachite': 0x2E8B57, 'red': 0xE53935, 'orange': 0xFB8C00, 'yellow': 0xFDD835, 'green': 0x43A047,
    'cyan': 0x29B6F6, 'blue': 0x1E88E5, 'violet': 0x8E24AA, 'grey': 0x9E9E9E,
}
def hx(r, g, b): return '#FF%02X%02X%02X' % tuple(round(v * 255) for v in (r, g, b))
def hls(c):
    r, g, b = ((c >> 16) & 255) / 255, ((c >> 8) & 255) / 255, (c & 255) / 255
    return colorsys.rgb_to_hls(r, g, b)
FG = '''<?xml version="1.0" encoding="utf-8"?>
<!-- згенеровано tools/gen_icons.py: значок старого «Розкладу» (таблиця, шапка, рядок «зараз» кольором акценту),
     трохи зменшений і по центру, щоб у круглій масці лишався запас -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:pivotX="54" android:pivotY="54" android:scaleX="0.86" android:scaleY="0.86">
        <path android:fillColor="{ac}" android:pathData="M32,54.3 H76 V63.7 H32 Z" />
        <path android:fillColor="{fg}" android:pathData="M32,35 H76 V45 H32 Z" />
        <path android:strokeColor="{fg}" android:strokeWidth="3" android:strokeLineJoin="round"
            android:pathData="M32,35 H76 V73 H32 Z M32,54.3 H76 M32,63.7 H76 M44,45 V73" />
    </group>
</vector>
'''
ICON = '''<?xml version="1.0" encoding="utf-8"?>
<!-- згенеровано tools/gen_icons.py -->
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/icon_bg_{n}" />
    <foreground android:drawable="@drawable/ic_launcher_fg_{n}" />
    <monochrome android:drawable="@drawable/ic_launcher_mono" />
</adaptive-icon>
'''
colors = ['<?xml version="1.0" encoding="utf-8"?>', '<!-- згенеровано tools/gen_icons.py -->', '<resources>']
for n, c in ACCENTS.items():
    h, l, s = hls(c)
    if n == 'grey': s = 0.0
    bg = hx(*colorsys.hls_to_rgb(h, 0.13, s * 0.55))
    fg = hx(*colorsys.hls_to_rgb(h, 0.94, s * 0.45))
    ac = hx(*colorsys.hls_to_rgb(h, max(0.45, min(l, 0.58)), max(s, 0.55) if n != 'grey' else 0.0))
    colors.append(f'    <color name="icon_bg_{n}">{bg}</color>')
    open(f'{ROOT}/drawable/ic_launcher_fg_{n}.xml', 'w').write(FG.format(fg=fg, ac=ac, bg=bg))
    open(f'{ROOT}/mipmap-anydpi-v26/ic_launcher_{n}.xml', 'w').write(ICON.format(n=n))
colors.append('</resources>')
open(f'{ROOT}/drawable/ic_launcher_mono.xml', 'w').write(FG.format(fg='#FFFFFFFF', ac='#FFFFFFFF', bg='#00000000'))
open(f'{ROOT}/values/icon_colors.xml', 'w').write('\n'.join(colors) + '\n')
print('ok', len(ACCENTS))
