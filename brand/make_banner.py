#!/usr/bin/env python3
"""
Банер «Розкладу» у стилі самого застосунку: темний фон, значок і назва ліворуч, праворуч —
екран застосунку (картка «Зараз» з відліком, смуга дня, таблиця, повзунки).

Як змінити: тексти й версія — у блоці ТЕКСТИ нижче; події на екрані — у EVENTS.
Запуск:  python3 brand/make_banner.py        → brand/banner-telegram.svg (+ .png, якщо є rsvg-convert)
SVG відкривається й правиться у Figma / Inkscape (усі написи — звичайний текст, групи підписані).
Шрифт: Google Sans / Roboto / Noto Sans (що є в системі).
"""
import os
import shutil
import subprocess

# ---------------- ТЕКСТИ ----------------
TITLE = "Rozklad"
LINES = ["A schedule of anything: events,", "tables, notes, checklists and a widget."]
PILLS = ["v2.0", "Android 8+", "No server"]
APP_TITLE = "My day"
APP_DATE = "Thursday, 11 December"
NOW_LABEL, NOW_NAME = "Now · event 2", "Meeting"
LEFT_LABEL, LEFT_VALUE = "Left", "42:29"
BREAK_LABEL, BREAK_VALUE = "Break", "15 min"
EVENTS = [("08:30–09:15", "Planning"), ("09:20–10:05", "Meeting"), ("10:20–11:05", "Mail"),
          ("11:20–12:05", "Lunch"), ("12:20–13:05", "Sport")]
NOW_ROW = 1                     # яка подія зараз (з нуля)
PAGES = ["Events", "Time", "Year", "Notes", "Shopping"]
DAYS = ["MO", "TU", "WE", "TH", "FR"]
TODAY = 3

# ---------------- КОЛЬОРИ (як у темній темі з білим акцентом) ----------------
BG, BG2 = "#0E0E0F", "#161618"
CARD, RAISED = "#1C1C1E", "#2A2A2D"
T1, T2, T3 = "#F1F2F1", "#A6A6AB", "#7C7C82"
LINE = "rgba(241,242,241,0.14)"
ACCENT = "#F1F8F3"
FONT = "Google Sans, Roboto, Noto Sans, sans-serif"

W, H = 1920, 1080


def esc(s):
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def text(x, y, s, size, fill=T1, weight=400, anchor="start", extra=""):
    return (f'<text x="{x}" y="{y}" font-family="{FONT}" font-size="{size}" font-weight="{weight}" '
            f'fill="{fill}" text-anchor="{anchor}" {extra}>{esc(s)}</text>')


def card(x, y, w, h, r=28, fill=CARD):
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{r}" fill="{fill}" stroke="{LINE}" stroke-width="2"/>'


def logo(x, y, size):
    # значок застосунку: таблиця з рядком «зараз» (як ic_launcher_fg_grey)
    k = size / 108
    return (f'<g id="logo" transform="translate({x} {y}) scale({k})">'
            f'<rect width="108" height="108" rx="26" fill="{CARD}" stroke="{LINE}" stroke-width="1.5"/>'
            '<g transform="translate(54 54) scale(1.05) translate(-54 -54)">'
            '<path d="M32,54.3 H76 V63.7 H32 Z" fill="#949494"/>'
            '<path d="M32,35 H76 V45 H32 Z" fill="#F0F0F0"/>'
            '<path d="M32,35 H76 V73 H32 Z M32,54.3 H76 M32,63.7 H76 M44,45 V73" fill="none" stroke="#F0F0F0" stroke-width="3" stroke-linejoin="round"/>'
            '</g></g>')


def phone(x0, y0):
    pw, ph = 600, 900
    o = [f'<g id="phone" transform="translate({x0} {y0})">',
         f'<rect x="-14" y="-14" width="{pw + 28}" height="{ph + 28}" rx="66" fill="#050505" stroke="#2C2C2F" stroke-width="3"/>',
         f'<rect width="{pw}" height="{ph}" rx="54" fill="#121213"/>',
         '<clipPath id="screen"><rect width="600" height="900" rx="54"/></clipPath><g clip-path="url(#screen)">']
    # шапка
    o.append(text(36, 92, APP_TITLE, 36, weight=700))
    o.append(text(36, 126, APP_DATE, 21, T2))
    o.append(f'<g stroke="{T1}" stroke-width="3.5" stroke-linecap="round" fill="none">'
             f'<path d="M478 80 h28 M492 66 v28"/></g>'
             # шестерня (значок Material «Settings»)
             f'<path transform="translate(535 63) scale(1.45)" fill="{T1}" d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58c.18-.14.23-.41.12-.61l-1.92-3.32c-.12-.22-.37-.29-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54c-.04-.24-.24-.41-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96c-.22-.08-.47 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58c-.18.14-.23.41-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z"/>')
    # картка «Зараз»
    cx, cy, cw, chh = 24, 148, 552, 264
    o.append('<g id="now-card">' + card(cx, cy, cw, chh))
    o.append(text(cx + 22, cy + 40, NOW_LABEL, 21, T1, 600))
    o.append(text(cx + 30, cy + 86, NOW_NAME, 36, T1, 700))
    o.append(f'<path d="M{cx + 22} {cy + 106} H{cx + cw - 22}" stroke="{LINE}" stroke-width="2"/>')
    o.append(f'<path d="M{cx + cw // 2} {cy + 106} V{cy + 192}" stroke="{LINE}" stroke-width="2"/>')
    o.append(text(cx + 34, cy + 136, LEFT_LABEL, 19, T2))
    o.append(text(cx + 34, cy + 180, LEFT_VALUE, 42, T1, 700))
    o.append(text(cx + cw // 2 + 20, cy + 136, BREAK_LABEL, 19, T2))
    o.append(text(cx + cw // 2 + 20, cy + 180, BREAK_VALUE, 42, T1, 700))
    o.append(f'<path d="M{cx + 22} {cy + 192} H{cx + cw - 22}" stroke="{LINE}" stroke-width="2"/>')
    # смуга дня
    bx, bw, by = cx + 34, cw - 68, cy + 214
    n = len(EVENTS)
    seg = bw / n
    for i in range(n):
        sx = bx + i * seg
        if i < NOW_ROW:
            fill = "rgba(241,248,243,0.45)"
        else:
            fill = "rgba(241,242,241,0.16)"
        o.append(f'<rect x="{sx:.1f}" y="{by}" width="{seg - 8:.1f}" height="9" rx="3" fill="{fill}"/>')
        if i == NOW_ROW:
            o.append(f'<rect x="{sx:.1f}" y="{by}" width="{(seg - 8) * 0.38:.1f}" height="9" rx="3" fill="{ACCENT}"/>')
            o.append(f'<path d="M{sx + (seg - 8) * 0.38:.1f} {by - 6} V{by + 15}" stroke="{T1}" stroke-width="2.5"/>')
    o.append(text(bx, by + 38, EVENTS[0][0][:5], 16, T2))
    o.append(text(bx + bw - 8, by + 38, EVENTS[-1][0][-5:], 16, T2, anchor="end"))
    o.append('</g>')
    # таблиця
    tx, ty, tw = 24, 430, 552
    rh = 42
    th = 70 + 40 + rh * len(EVENTS) + 14
    o.append('<g id="table">' + card(tx, ty, tw, th))
    o.append(text(tx + 22, ty + 44, "Events · Thursday", 21, T1, 600))
    hy = ty + 84
    c1, c2 = tx + 70, tx + 260
    o.append(text(tx + 40, hy, "#", 17, T2, 600, anchor="middle") + text(c1 + 14, hy, "Time", 17, T2, 600) + text(c2 + 16, hy, "Event", 17, T2, 600))
    top = hy + 14
    o.append(f'<path d="M{tx + 22} {top} H{tx + tw - 22}" stroke="{LINE}" stroke-width="2"/>')
    for i, (t, name) in enumerate(EVENTS):
        ry = top + i * rh
        if i == NOW_ROW:
            o.append(f'<rect x="{tx + 22}" y="{ry + 3}" width="{tw - 44}" height="{rh - 6}" rx="10" fill="rgba(241,248,243,0.20)" stroke="{ACCENT}" stroke-width="2.5"/>')
        elif i == NOW_ROW + 1:
            o.append(f'<rect x="{tx + 22}" y="{ry + 3}" width="{tw - 44}" height="{rh - 6}" rx="10" fill="rgba(241,248,243,0.10)"/>')
        w = 700 if i == NOW_ROW else 400
        o.append(text(tx + 40, ry + 29, str(i + 1), 21, T1, w, anchor="middle"))
        o.append(text(c1 + 14, ry + 29, t, 21, T1, w))
        o.append(text(c2 + 16, ry + 29, name, 21, T1, w))
        if i < len(EVENTS) - 1:
            o.append(f'<path d="M{tx + 22} {ry + rh} H{tx + tw - 22}" stroke="{LINE}" stroke-width="1.5"/>')
    o.append(f'<path d="M{c1} {hy - 24} V{top + rh * len(EVENTS)} M{c2} {hy - 24} V{top + rh * len(EVENTS)}" stroke="{LINE}" stroke-width="1.5"/>')
    o.append('</g>')
    # повзунок сторінок і днів
    def slider(y, labels, sel, h, size, dot=None):
        s = [f'<rect x="24" y="{y}" width="552" height="{h}" rx="{h // 2}" fill="{CARD}" stroke="{LINE}" stroke-width="2"/>']
        segw = 552 / len(labels)
        for i, l in enumerate(labels):
            mx = 24 + segw * i + segw / 2
            if i == sel:
                s.append(f'<rect x="{24 + segw * i + 6:.1f}" y="{y + 6}" width="{segw - 12:.1f}" height="{h - 12}" rx="{(h - 12) // 2}" fill="{RAISED}"/>')
            s.append(text(f"{mx:.1f}", y + h / 2 + size * 0.36, l, size, T1 if i == sel else T2, 700 if i == sel else 500, anchor="middle"))
            if dot == i:
                s.append(f'<circle cx="{mx:.1f}" cy="{y + h - 11}" r="3.5" fill="{ACCENT}"/>')
        return "".join(s)
    sy = ty + th + 14
    o.append('<g id="sliders">' + slider(sy, PAGES, 0, 48, 18) + slider(sy + 58, DAYS, TODAY, 54, 21, dot=TODAY) + '</g>')
    o.append('</g></g>')
    return "\n".join(o)


def banner():
    o = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" height="{H}">',
         f'<defs><linearGradient id="bg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="{BG2}"/><stop offset="1" stop-color="{BG}"/></linearGradient></defs>',
         f'<rect id="background" width="{W}" height="{H}" fill="url(#bg)"/>',
         logo(150, 250, 150),
         f'<g id="texts">{text(144, 540, TITLE, 132, T1, 700)}']
    for i, l in enumerate(LINES):
        o.append(text(150, 622 + i * 54, l, 40, T2))
    o.append('</g><g id="pills">')
    x = 150
    for p in PILLS:
        w = 34 + len(p) * 17
        o.append(f'<rect x="{x}" y="770" width="{w}" height="58" rx="29" fill="{CARD}" stroke="{LINE}" stroke-width="2"/>')
        o.append(text(x + w / 2, 808, p, 26, T1, 500, anchor="middle"))
        x += w + 16
    o.append('</g>')
    o.append(phone(1170, 90))
    o.append('</svg>')
    return "\n".join(o)


if __name__ == "__main__":
    here = os.path.dirname(os.path.abspath(__file__))
    svg = os.path.join(here, "banner-telegram.svg")
    open(svg, "w", encoding="utf-8").write(banner())
    print("SVG:", svg)
    if shutil.which("rsvg-convert"):
        png = svg[:-4] + ".png"
        subprocess.run(["rsvg-convert", "-w", str(W), "-o", png, svg], check=True)
        print("PNG:", png)
