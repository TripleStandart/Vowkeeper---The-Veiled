#!/usr/bin/env python3
"""Fails (exit 1) if an English text shown to players has no German entry in LangDe.java.
Looks at string literals in lines that call translating helpers (L.t, L.f, messages, screen texts, tooltips)."""
import re, sys, pathlib
root = pathlib.Path(__file__).resolve().parent.parent
de = set()
lit = r'"((?:[^"\\]|\\.)*)"'
for m in re.finditer(r'p\(' + lit + r'\s*,', (root / 'src/main/java/net/veiled/core/LangDe.java').read_text(encoding='utf-8')):
    de.add(m.group(1))
CALLS = re.compile(r'\b(L\.t|L\.f|message|actionbar|actionBar|text|textCentered|textRight|textScaled\w*|region|button|chip|tip|say|fail|warn|fit|add|Row)\s*\(|\breturn "|List\.of\("')
SKIP_FILES = {'LangDe.java', 'Story.java'}
missing = {}
for f in list(root.glob('src/main/java/**/*.java')) + list(root.glob('src/client/java/**/*.java')):
    if f.name in SKIP_FILES or '/vowkeeper/' in str(f).replace('\\', '/') and 'VeiledBridge' not in f.name: continue
    for n, line in enumerate(f.read_text(encoding='utf-8').splitlines(), 1):
        s = line.strip()
        if s.startswith('//') or s.startswith('*') or 'LOG.' in s or '@' in s[:1]: continue
        if not CALLS.search(s): continue
        for m in re.finditer(lit, s):
            t = m.group(1)
            if not re.search(r'[A-Za-z]{2,}', t) or (' ' not in t.strip() and not f.name.startswith('Settings')): continue
            if re.fullmatch(r'[a-z0-9_:./%-]+', t) and (' ' not in t and not f.name.startswith('Settings') or '_' in t or ':' in t) or t.startswith('minecraft:'): continue
            if t not in de: missing.setdefault(t, f'{f.relative_to(root)}:{n}')
for t, where in sorted(missing.items(), key=lambda x: x[1]):
    print(f'{where}\t{t}')
print(f'{len(missing)} texts without German', file=sys.stderr)
sys.exit(1 if missing else 0)
