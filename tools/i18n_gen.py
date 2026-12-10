#!/usr/bin/env python3
"""Генерує core/.../I18nData.kt з tools/i18n_ru.json і tools/i18n_en.json."""
import json, os
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
def q(s): return '"' + s.replace('"', '\\"').replace('$', '\\$') + '"'
out = ['package rozklad.app.o.core', '', '// Згенеровано tools/i18n_wrap.py + tools/i18n_*.json — не редагувати вручну.',
       '@Suppress("SpellCheckingInspection")', 'internal object I18nData {']
for name in ('RU', 'EN'):
    d = json.load(open(os.path.join(root, 'tools', f'i18n_{name.lower()}.json'), encoding='utf-8'))
    out.append(f'    val {name}: Map<String, String> by lazy {{ mapOf(')
    out += [f'        {q(k)} to {q(v)},' for k, v in sorted(d.items())]
    out.append('    ) }')
    if name == 'RU': out.append('')
out.append('}')
open(os.path.join(root, 'core/src/main/kotlin/rozklad/app/o/core/I18nData.kt'), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
