#!/usr/bin/env python3
"""
Проходить «Розклад» на емуляторі, як людина: порожній перший запуск, «Додати», імпорт тестового
розкладу (tools/device/test-schedule.json) з екраном підтвердження, головний екран списком і сторінками,
кожна сторінка повзунком, ефект «Стос» із гортанням пальцем, налаштування, а ще — низьке вікно (2×1)
і широке (планшет). Після кожного кроку — знімок і слова з екрана (видно, що показала ця версія Android).
Відсутня важлива кнопка записується в walk-errors.txt (збірка червоніє). Використання: walk.py <api>
"""
import os
import re
import subprocess
import sys
import time

PKG = os.environ.get("PKG", "rozklad.app.o.debug")
API = sys.argv[1] if len(sys.argv) > 1 else "?"
OUT = os.environ.get("OUT", f"device-report/api-{API}")
os.makedirs(OUT, exist_ok=True)
errors = []
step = 0


def adb(*args, timeout=60):
    try:
        return subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        return ""


def nodes():
    for _ in range(3):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", timeout=30)
        xml = adb("shell", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in xml:
            out = []
            for m in re.finditer(r"<node ([^>]*?)/?>", xml):
                a = dict(re.findall(r'([\w-]+)="([^"]*)"', m.group(1)))
                b = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", a.get("bounds", ""))
                if not b:
                    continue
                x1, y1, x2, y2 = map(int, b.groups())
                if x2 > x1 and y2 > y1:
                    text = (a.get("text") or a.get("content-desc") or "").strip()
                    out.append({"text": text, "x": (x1 + x2) // 2, "y": (y1 + y2) // 2, "pkg": a.get("package", ""),
                                "cls": a.get("class", "")})
            return out
        time.sleep(2)
    return []


def shot(name):
    global step
    dismiss_anr(nodes())
    step += 1
    fn = f"{OUT}/{step:02d}-{name}.png"
    adb("shell", "screencap", "-p", "/sdcard/s.png")
    adb("pull", "/sdcard/s.png", fn)
    words = [n["text"] for n in nodes() if n["text"] and n["pkg"] == PKG]
    line = " | ".join(dict.fromkeys(words))[:600]
    print(f"[{step:02d} {name}] {line}")
    with open(f"{OUT}/screens.txt", "a", encoding="utf-8") as f:
        f.write(f"{step:02d} {name}: {line}\n")


def dismiss_anr(ns):
    """Повільний емулятор інколи показує «System UI isn't responding» поверх усього — натиснути «Wait»."""
    if any("isn't responding" in n["text"] or "не відповідає" in n["text"] for n in ns):
        for n in ns:
            if n["text"] in ("Wait", "Зачекати", "Очікувати"):
                adb("shell", "input", "tap", str(n["x"]), str(n["y"]))
                time.sleep(2)
                return True
    return False


def tap_text(rx, must=False, wait=2.0):
    for _ in range(3):
        ns = nodes()
        if dismiss_anr(ns):
            ns = nodes()
        for n in ns:
            if n["text"] and re.search(rx, n["text"]):
                adb("shell", "input", "tap", str(n["x"]), str(n["y"]))
                time.sleep(wait)
                return True
        time.sleep(1.5)
    print(f"  (не знайдено: {rx})")
    if must:
        errors.append(f"не знайдено кнопку «{rx}»")
    return False


def back():
    adb("shell", "input", "keyevent", "4")
    time.sleep(1.5)


def hide_keyboard():
    """Клавіатуру ховає «назад» — лише коли вона відкрита (без неї «назад» пішов би з екрана)."""
    if re.search(r"(mInputShown|isInputViewShown)=true", adb("shell", "dumpsys", "input_method", timeout=20)):
        back()


def start():
    act = adb("shell", "cmd", "package", "resolve-activity", "--brief", "-c", "android.intent.category.LAUNCHER", PKG).strip().splitlines()
    comp = act[-1].strip() if act else f"{PKG}/rozklad.app.o.MainActivity"
    adb("shell", "am", "start", "-W", "-n", comp, timeout=60)
    time.sleep(4)


size = re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
W, H = (int(size.group(1)), int(size.group(2))) if size else (1080, 2400)


def swipe(x1, x2, ms=600):
    y = H // 2
    adb("shell", "input", "swipe", str(x1), str(y), str(x2), str(y), str(ms))
    time.sleep(1.2)


start()
shot("first-run")
tap_text(r"^Додати$")
shot("add-dialog")
back()

# імпорт тестового розкладу текстом (як «Поділитися» з іншого застосунку) → екран підтвердження
data = open("tools/device/test-schedule.json", encoding="utf-8").read().replace("'", "’")
adb("shell", f"am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '{data}' -n {PKG}/rozklad.app.o.MainActivity")
time.sleep(4)
shot("receive")
if tap_text(r"^Прийняти$", must=True, wait=3):
    tap_text(r"^7-А$", wait=2)
shot("home-list")
swipe(W // 2, W // 2)  # нічого не робить — лише перевірка, що екран живий
adb("shell", "input", "swipe", str(W // 2), str(H * 3 // 4), str(W // 2), str(H // 4), "500")
time.sleep(1.5)
shot("home-list-scrolled")

# назад угору (кнопка налаштувань — у шапці), потім налаштування → головний екран: сторінками + ефект «Стос»
for _ in range(8):   # гортати вгору, поки не видно шапки з кнопкою налаштувань (повільний емулятор)
    adb("shell", "input", "swipe", str(W // 2), str(H // 4), str(W // 2), str(H * 3 // 4), "400")
    time.sleep(0.8)
    if any(n["text"] == "Налаштування" for n in nodes()):
        break
tap_text(r"^Налаштування$", must=True)
time.sleep(2)
shot("settings")
tap_text(r"^Головний екран$", must=True)
tap_text(r"^Сторінками")
tap_text(r"^Стос$")
shot("home-settings")
back(); back()
time.sleep(2)
shot("home-pages")
for label in ["Дзвінки", "Рік", "Їжа", "Евак.", "Черг.", "Покупк", "Уроки"]:
    if tap_text(rf"^{label}", wait=2.5):
        shot(f"page-{label.strip('.')}")
for i in range(3):
    swipe(W * 9 // 10, W // 10, 700)
shot("stack-swiped")
for i in range(3):
    swipe(W // 8, W * 9 // 10, 700)
shot("stack-back")

# нові блоки: чек-лист і відлік (через «+» на головному)
for kind in ["Чек-лист", "Відлік"]:
    if tap_text(r"^Додати$", must=True):
        tap_text(rf"^{kind}$", must=True, wait=2.5)
        shot(f"add-{kind}")
        back()
        time.sleep(1)
shot("home-with-new-blocks")

# конвертер валют (через «+»): друга пара в налаштуванні блоку, потім на його сторінці сума в правому
# полі — ліве має перерахуватися саме (поля рахують в обидва боки)
def money_fields():
    """Поля сум конвертера на екрані: ті, де є цифри (порожні поля інших блоків не беремо)."""
    return [n for n in nodes() if n["pkg"] == PKG and n["cls"].endswith("EditText") and re.search(r"\d", n["text"])]


def amount(n):
    m = re.search(r"\d[\d\s.,]*", n["text"])
    return m.group(0).strip() if m else ""


if tap_text(r"^Додати$", must=True):
    if tap_text(r"^Конвертер валют$", must=True, wait=2.5):
        shot("add-converter")
        tap_text(r"^Додати пару валют$", must=True, wait=2)
        shot("converter-two-pairs")
        back()
        time.sleep(1.5)
tap_text(r"^Валюти", wait=3)
shot("page-converter")
fs = money_fields()
if len(fs) >= 2:
    before = amount(fs[0])
    adb("shell", "input", "tap", str(fs[1]["x"]), str(fs[1]["y"]))
    time.sleep(1)
    adb("shell", "input", "keyevent", "123", *["67"] * 16)   # у кінець поля й стерти пораховане
    adb("shell", "input", "text", "100")
    time.sleep(1.5)
    fs = money_fields()
    after = amount(fs[0]) if fs else ""
    print(f"  converter: left field {before!r} -> {after!r} after 100 typed in the right one")
    if not after or after == before:
        errors.append("конвертер: сума в правому полі не перерахувала ліве")
    shot("converter-both-ways")
    hide_keyboard()
else:
    print(f"  (converter: {len(fs)} amount field(s) on its page — no rates on the emulator?)")

# стилі: зберегти поточний вигляд
tap_text(r"^Налаштування$", must=True)
tap_text(r"^Стилі, тема", must=True)   # пункт «Вигляд» (заголовок групи має ту саму назву — тиснемо на підпис)
tap_text(r"^Зберегти поточний вигляд як стиль$", must=True)
tap_text(r"^Зберегти$", must=True)
shot("style-saved")
back()
time.sleep(1)

# мої розклади: новий порожній, потім назад до тестового
tap_text(r"^Розклад$", must=True)
shot("my-schedules")
tap_text(r"^Новий розклад$", must=True, wait=2.5)
shot("new-schedule-editor")
back()
tap_text(r"^Вийти$", must=True)   # порожній новий розклад не зберігаємо
back()
time.sleep(1.5)
shot("after-new-schedule")
tap_text(r"^Налаштування$")
tap_text(r"^Розклад$")
tap_text(r"^Тестовий розклад$", must=True)
back()
time.sleep(1.5)
shot("switched-back")

# назад на головний екран (після налаштувань), потім інші розміри вікна
for _ in range(4):
    back()
start()
# інші розміри вікна: низьке (2×1) і широке (планшет боком)
adb("shell", "wm", "size", f"{W}x{max(700, W // 2)}")
time.sleep(3)
start()
shot("window-short")
adb("shell", "input", "swipe", str(W // 2), str(W // 3), str(W // 2), "60", "500")
time.sleep(1.5)
shot("window-short-scrolled")
adb("shell", "wm", "size", f"{max(W, 1600)}x{1000}")
time.sleep(3)
start()
shot("window-wide")
adb("shell", "wm", "size", "reset")
time.sleep(3)
start()
shot("window-normal")

# великий шрифт і великий масштаб екрана (як у людей зі слабким зором): нічого не має обрізатися чи впасти
adb("shell", "settings", "put", "system", "font_scale", "1.3")
dens = re.search(r"(\d+)", adb("shell", "wm", "density"))
if dens:
    adb("shell", "wm", "density", str(int(int(dens.group(1)) * 1.15)))
time.sleep(3)
start()
shot("big-font-home")
tap_text(r"^Налаштування$")
time.sleep(2)
shot("big-font-settings")
back()
adb("shell", "settings", "put", "system", "font_scale", "1.0")
adb("shell", "wm", "density", "reset")
time.sleep(3)

# інший час: урок, перерва, після подій, вихідний, канікули, після останнього періоду, перехід через північ
adb("root"); time.sleep(4)
adb("shell", "settings", "put", "global", "auto_time", "0")


def at(stamp, name, restart=True, wait=0):
    """stamp = MMDDhhmmYYYY.ss"""
    adb("shell", "date", stamp)
    adb("shell", "am", "broadcast", "-a", "android.intent.action.TIME_SET")
    if restart:
        adb("shell", "am", "force-stop", PKG)
        start()
    if wait:
        time.sleep(wait)
    shot(name)


at("120909002026.00", "time-lesson")           # середа, перший урок
at("120912152026.00", "time-break")            # середа, перерва
at("120916002026.00", "time-after")            # середа, після останнього
at("121210002026.00", "time-saturday")         # субота
at("071010002035.00", "time-summer")           # канікули «Літо»
at("091010002035.00", "time-after-periods")    # після останнього періоду
at("121123592026.45", "time-before-midnight")   # п'ятниця 23:59:45
time.sleep(25)
shot("time-after-midnight")                     # застосунок відкритий: день має сам змінитися на суботу
at("123123592026.50", "time-new-year-eve")
time.sleep(20)
shot("time-new-year")
adb("shell", "settings", "put", "global", "auto_time", "1")

if errors:
    open(f"{OUT}/walk-errors.txt", "w", encoding="utf-8").write("; ".join(errors))
print("walk done", "with problems: " + "; ".join(errors) if errors else "")
