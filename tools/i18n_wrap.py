#!/usr/bin/env python3
"""Обгортає кириличні рядки Kotlin у tr("…") (шаблони ${…} → %1, %2 + аргументи).
Режим --list: лише вивести ключі (без змін). Повторний запуск нічого не ламає: уже обгорнуті tr("…") пропускаються."""
import re, sys, os, json
CYR = re.compile('[А-Яа-яҐґЄєІіЇї’]')
ROOTS = ['app/src/main/kotlin', 'core/src/main/kotlin']
SKIP_FILES = {'I18n.kt', 'I18nData.kt'}

def scan_string(s, i):
    """s[i]=='"'; повертає (кінець_включно, частини) де частини = список ('lit', текст) / ('expr', код)."""
    assert s[i] == '"'
    if s.startswith('"""', i):
        j = s.index('"""', i + 3)
        return j + 2, None  # сирі рядки не чіпаємо
    i += 1; parts = []; buf = ''
    while True:
        c = s[i]
        if c == '\\':
            buf += s[i:i+2]; i += 2; continue
        if c == '"':
            if buf: parts.append(('lit', buf))
            return i, parts
        if c == '$' and i + 1 < len(s) and s[i+1] == '{':
            if buf: parts.append(('lit', buf)); buf = ''
            j = i + 2; depth = 1; start = j
            while depth:
                ch = s[j]
                if ch == '"':
                    e, _ = scan_string(s, j); j = e + 1; continue
                if ch == '{': depth += 1
                elif ch == '}': depth -= 1
                j += 1
            parts.append(('expr', s[start:j-1])); i = j; continue
        if c == '$' and i + 1 < len(s) and (s[i+1].isalpha() or s[i+1] == '_'):
            if buf: parts.append(('lit', buf)); buf = ''
            m = re.match(r'[A-Za-z_][A-Za-z0-9_]*', s[i+1:])
            parts.append(('expr', m.group(0))); i += 1 + len(m.group(0)); continue
        buf += c; i += 1

def process(src, keys, write):
    out = []; i = 0; n = len(src)
    while i < n:
        c = src[i]
        if src.startswith('//', i):
            j = src.find('\n', i); j = n if j < 0 else j
            out.append(src[i:j]); i = j; continue
        if src.startswith('/*', i):
            j = src.index('*/', i) + 2; out.append(src[i:j]); i = j; continue
        if c == "'":
            m = re.match(r"'(\\.|[^\\'])'", src[i:])
            if m: out.append(m.group(0)); i += len(m.group(0)); continue
        if c == '"':
            end, parts = scan_string(src, i)
            lit = src[i:end+1]
            line_start = src.rfind('\n', 0, i) + 1
            line = src[line_start:src.find('\n', i) if src.find('\n', i) >= 0 else n]
            before = src[max(0, i-3):i]
            wrapped = before.endswith('tr(')
            text = ''.join(p[1] for p in parts if p[0] == 'lit') if parts else ''
            if parts is None or wrapped or not CYR.search(text) or 'const val' in line or 'no-tr' in line or line.lstrip().startswith('@') or 'Regex(' in line:
                # усередині ${…} можуть бути свої рядки — обробити рекурсивно
                if parts:
                    rebuilt = '"'
                    for k, v in parts:
                        rebuilt += v if k == 'lit' else ('${' + process(v, keys, write) + '}' if not re.fullmatch(r'[A-Za-z_][A-Za-z0-9_]*', v) else '$' + v)
                    rebuilt += '"'
                    out.append(rebuilt if rebuilt != lit and not wrapped else lit)
                else:
                    out.append(lit)
                i = end + 1; continue
            key = ''; args = []
            for k, v in parts:
                if k == 'lit': key += v.replace('%', '%%')
                else:
                    args.append(process(v, keys, write)); key += '%' + str(len(args))
            keys.add(key)
            out.append('tr("' + key + '"' + ''.join(', ' + a for a in args) + ')')
            i = end + 1; continue
        out.append(c); i += 1
    return ''.join(out)

def main():
    write = '--write' in sys.argv
    keys = set()
    for root in ROOTS:
        for dp, _, fs in os.walk(root):
            for f in fs:
                if not f.endswith('.kt') or f in SKIP_FILES: continue
                p = os.path.join(dp, f); s = open(p, encoding='utf-8').read()
                r = process(s, keys, write)
                if write and r != s:
                    pkg = 'rozklad.app.o.core'
                    if 'import rozklad.app.o.core.tr\n' not in r and not p.startswith('core/'):
                        r = re.sub(r'(\npackage [^\n]+\n)', r'\1\nimport rozklad.app.o.core.tr\n', r, count=1)
                    open(p, 'w', encoding='utf-8').write(r)
    json.dump(sorted(keys), open('tools/i18n_keys.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
    print(len(keys), 'keys')

main()
