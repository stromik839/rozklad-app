#!/usr/bin/env python3
"""Друкує ключі tr("…") з коду, яких немає в tools/i18n_ru.json / i18n_en.json (JSON-список)."""
import json, os, re, sys
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ru = json.load(open(os.path.join(root, 'tools/i18n_ru.json'), encoding='utf-8'))
en = json.load(open(os.path.join(root, 'tools/i18n_en.json'), encoding='utf-8'))
pat = re.compile(r'\btr\(\s*"((?:[^"\\]|\\.)*)"')
keys = set()
for d in ('app/src/main', 'core/src/main'):
    for dp, _, fs in os.walk(os.path.join(root, d)):
        for f in fs:
            if f.endswith('.kt') and f != 'I18nData.kt':
                for k in pat.findall(open(os.path.join(dp, f), encoding='utf-8').read()):
                    keys.add(k.replace('\\"', '"').replace('\\$', '$'))
# назви, що перекладаються через tr(змінна): enum-ключі й готові назви
for d in ('app/src/main', 'core/src/main'):
    for dp, _, fs in os.walk(os.path.join(root, d)):
        for f in fs:
            if f.endswith('.kt'):
                for line in open(os.path.join(dp, f), encoding='utf-8'):
                    if 'no-tr' in line and 'Labels(' in line or 'PRESETS' in line:
                        keys.update(re.findall(r'"([^"]*[а-яіїєґА-ЯІЇЄҐ][^"]*)"', line))
missing = sorted(k for k in keys if k not in ru or k not in en)
json.dump(missing, sys.stdout, ensure_ascii=False, indent=0); print()
